package com.sonkupik.k500;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import java.util.*;

/** All GATT operations run on one Looper. No blocking waits or shared lock. */
@SuppressLint("MissingPermission")
final class BleTransport {
    interface Listener {
        void status(String s);
        void ready();
        void bytes(byte[] b);
        void failed(String s);
        void choose(List<Pair> pairs, java.util.function.Consumer<Pair> choose);
    }
    static final class Pair {
        final BluetoothGattCharacteristic tx,rx;
        Pair(BluetoothGattCharacteristic t,BluetoothGattCharacteristic r){tx=t;rx=r;}
        @Override public String toString(){return tx.getService().getUuid()+"\nTX "+tx.getUuid()+"\nRX "+rx.getUuid();}
    }
    private static final UUID CCCD=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    final Context context;final Handler h;final Listener listener;
    private BluetoothGatt gatt;private Pair pair;
    private int payload=20;private byte[] outgoing;private int offset,chunk;private Runnable sent;
    private Runnable deadline;private int phase; // 1 connecting,2 MTU,3 discovery,4 selection,5 subscribe,6 ready
    BleTransport(Context ctx,Handler handler,Listener l){context=ctx;h=handler;listener=l;}
    boolean isReady(){return gatt!=null&&phase==6;}
    void connect(BluetoothDevice d){
        close();phase=1;listener.status("Connecting");
        try{gatt=d.connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE);
            if(gatt==null){fail("Cannot open Bluetooth LE");return;}arm(12000,"BLE connection timeout");
        }catch(RuntimeException e){fail("Bluetooth unavailable: "+e.getClass().getSimpleName());}
    }
    private void arm(long ms,String message){cancelTimeout();deadline=()->fail(message);h.postDelayed(deadline,ms);}
    private void cancelTimeout(){if(deadline!=null){h.removeCallbacks(deadline);deadline=null;}}
    void close(){
        cancelTimeout();BluetoothGatt old=gatt;gatt=null;phase=0;pair=null;outgoing=null;sent=null;payload=20;
        if(old!=null)try{old.disconnect();old.close();}catch(RuntimeException ignored){try{old.close();}catch(RuntimeException ignored2){}}
    }
    private void fail(String msg){close();listener.failed(msg);}
    private void discover(){
        phase=3;listener.status("Discovering services");
        try{if(!gatt.discoverServices()){fail("GATT discovery rejected");return;}arm(10000,"Service discovery timeout");}
        catch(RuntimeException e){fail("Service discovery unavailable");}
    }
    private void services(){
        cancelTimeout();List<Pair> candidates=new ArrayList<>();
        for(BluetoothGattService s:gatt.getServices()){
            String uuid=s.getUuid().toString();
            if(uuid.startsWith("000018")&&uuid.endsWith("-0000-1000-8000-00805f9b34fb"))continue;
            for(BluetoothGattCharacteristic tx:s.getCharacteristics()){
                if((tx.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0)continue;
                for(BluetoothGattCharacteristic rx:s.getCharacteristics()){
                    if((rx.getProperties()&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0&&rx.getDescriptor(CCCD)!=null)candidates.add(new Pair(tx,rx));
                }
            }
        }
        if(candidates.isEmpty()){fail("No K500-compatible write/notify GATT service");return;}
        if(candidates.size()==1){subscribe(candidates.get(0));return;}
        phase=4;BluetoothGatt owner=gatt;arm(60000,"GATT channel selection timed out");
        listener.choose(candidates,p->{if(owner==gatt&&phase==4)subscribe(p);});
    }
    private void subscribe(Pair p){
        cancelTimeout();pair=p;phase=5;listener.status("Enabling notifications");
        try{
            BluetoothGattDescriptor d=p.rx.getDescriptor(CCCD);
            byte[] value=(p.rx.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
            if(!gatt.setCharacteristicNotification(p.rx,true)){fail("Notifications unavailable");return;}
            boolean accepted;
            if(Build.VERSION.SDK_INT>=33)accepted=gatt.writeDescriptor(d,value)==BluetoothStatusCodes.SUCCESS;
            else{d.setValue(value);accepted=gatt.writeDescriptor(d);}
            if(!accepted){fail("Notification subscription rejected");return;}arm(5000,"Notification subscription timeout");
        }catch(RuntimeException e){fail("Cannot subscribe to K500");}
    }
    /** Exactly one frame in flight. GATT callback paces ATT fragments; no retry of uncertain writes. */
    void send(byte[] frame,Runnable complete){
        if(!isReady()||outgoing!=null){fail("Transport not ready");return;}
        outgoing=frame.clone();offset=0;sent=complete;writeNext();
    }
    private void writeNext(){
        if(offset==outgoing.length){cancelTimeout();outgoing=null;Runnable r=sent;sent=null;r.run();return;}
        chunk=Math.min(payload,outgoing.length-offset);
        byte[] data=Arrays.copyOfRange(outgoing,offset,offset+chunk);
        int type=(pair.tx.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0?BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT:BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        try{
            boolean accepted;
            if(Build.VERSION.SDK_INT>=33)accepted=gatt.writeCharacteristic(pair.tx,data,type)==BluetoothStatusCodes.SUCCESS;
            else{pair.tx.setWriteType(type);pair.tx.setValue(data);accepted=gatt.writeCharacteristic(pair.tx);}
            if(!accepted){fail("GATT write rejected");return;}arm(4000,"GATT write timeout");
        }catch(RuntimeException e){fail("GATT write unavailable");}
    }
    private final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){h.post(()->{
            if(g!=gatt)return;if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){fail("K500 disconnected ("+status+")");return;}
            if(state==BluetoothProfile.STATE_CONNECTED&&phase==1){
                cancelTimeout();phase=2;listener.status("Negotiating BLE");
                try{if(g.requestMtu(247)){arm(5000,"MTU negotiation timeout");}else discover();}catch(RuntimeException e){discover();}
            }
        });}
        @Override public void onMtuChanged(BluetoothGatt g,int mtu,int status){h.post(()->{
            if(g!=gatt||phase!=2)return;cancelTimeout();if(status==BluetoothGatt.GATT_SUCCESS)payload=Math.max(20,Math.min(512,mtu-3));discover();
        });}
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){h.post(()->{if(g!=gatt||phase!=3)return;if(status==0)services();else fail("Service discovery failed "+status);});}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){h.post(()->{
            if(g!=gatt||phase!=5||pair==null||d.getCharacteristic()!=pair.rx||!CCCD.equals(d.getUuid()))return;
            cancelTimeout();if(status!=0){fail("Notification subscription failed "+status);return;}phase=6;listener.ready();
        });}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){h.post(()->{
            if(g!=gatt||phase!=6||pair==null||c!=pair.tx||outgoing==null)return;
            cancelTimeout();if(status!=0){fail("GATT write failed "+status);return;}offset+=chunk;writeNext();
        });}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v){byte[] copy=v.clone();h.post(()->{if(g==gatt&&pair!=null&&c==pair.rx&&phase==6)listener.bytes(copy);});}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            if(Build.VERSION.SDK_INT>=33)return;
            byte[] v=c.getValue();if(v!=null)onCharacteristicChanged(g,c,v);
        }
    };
}
