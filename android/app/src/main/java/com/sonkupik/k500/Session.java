package com.sonkupik.k500;

import android.os.Handler;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import java.util.*;
import java.util.function.Consumer;

/** One asynchronous owner of protocol request/response and immutable epoch boundaries. */
final class Session implements BleTransport.Listener {
    interface Ui { void changed();void choose(List<BleTransport.Pair> pairs,Consumer<BleTransport.Pair> c); }
    private final Handler h;private final BleTransport transport;private final Ui ui;
    private final Protocol.Parser parser=new Protocol.Parser();
    private final LinkedHashMap<String,byte[]> pending=new LinkedHashMap<>();
    private byte[] hardware,desired,readback;
    private int readPos,epoch,slot=0;private boolean live,busy;private String status="OFFLINE";
    private Runnable timeout,heartbeat,debounce;private Exchange exchange;
    private BluetoothDevice lastDevice;private boolean reconnectAllowed;private int attempts;
    private static final class Exchange {
        final int expected;final Consumer<Protocol.Reply> done;boolean sent;Protocol.Reply reply;
        Exchange(int e,Consumer<Protocol.Reply>d){expected=e;done=d;}
    }
    Session(Context ctx,Handler handler,Ui u){h=handler;ui=u;transport=new BleTransport(ctx,h,this);}
    boolean live(){return live;}
    boolean busy(){return busy;}
    BluetoothDevice connectedDevice(){return live?lastDevice:null;}
    String status(){return status;}
    int slot(){return slot;}
    byte[] state(){return live?desired:null;}
    void connect(BluetoothDevice d){lastDevice=d;reconnectAllowed=true;attempts=0;startConnect();}
    private void startConnect(){clearSession();busy=true;status="CONNECTING";ui.changed();transport.connect(lastDevice);}
    void disconnect(){reconnectAllowed=false;clearSession();transport.close();status="OFFLINE";ui.changed();}
    private void clearSession(){
        epoch++;live=false;busy=false;hardware=null;desired=null;readback=null;slot=0;pending.clear();exchange=null;parser.reset();
        if(timeout!=null)h.removeCallbacks(timeout);if(heartbeat!=null)h.removeCallbacks(heartbeat);if(debounce!=null)h.removeCallbacks(debounce);
        timeout=null;heartbeat=null;debounce=null;
    }
    @Override public void status(String s){status=s;ui.changed();}
    @Override public void choose(List<BleTransport.Pair> p,Consumer<BleTransport.Pair> c){ui.choose(p,c);}
    @Override public void ready(){
        status="Checking K500";ui.changed();
        request(Protocol.heartbeat(),0xe3,reply->request(Protocol.handshake(),0xc0,r->{if(r.data.length==0){failed("Missing handshake identity");return;}slot=Protocol.clamp(Protocol.u(r.data[0])+1,1,10);startReadback();}));
    }
    @Override public void failed(String msg){
        boolean wasLive=live;clearSession();transport.close();status=msg;ui.changed();
        if(wasLive&&reconnectAllowed&&lastDevice!=null&&attempts<2){int token=epoch;long delay=1000L<<attempts++;h.postDelayed(()->{if(token==epoch&&reconnectAllowed)startConnect();},delay);}
    }
    private void request(byte[] bytes,int expected,Consumer<Protocol.Reply> done){
        if(exchange!=null){failed("Internal request overlap");return;}
        Exchange x=new Exchange(expected,done);exchange=x;
        timeout=()->{if(exchange==x)failed("No K500 reply · "+Integer.toHexString(expected));};h.postDelayed(timeout,8500);
        transport.send(bytes,()->{if(exchange!=x)return;x.sent=true;if(expected<0)finish(x,null);else if(x.reply!=null)finish(x,x.reply);});
    }
    private void finish(Exchange x,Protocol.Reply r){
        if(exchange!=x)return;if(timeout!=null)h.removeCallbacks(timeout);timeout=null;exchange=null;x.done.accept(r);
    }
    @Override public void bytes(byte[] b){
        Exchange current=exchange; // one RX notification cannot acknowledge a request just created by its own callback
        for(Protocol.Reply r:parser.feed(b)){
            if(current!=null&&exchange==current&&current.expected==r.cmd&&current.reply==null){
                current.reply=r;if(current.sent)finish(current,r);
            }
        }
    }
    private void startReadback(){
        live=false;busy=true;readback=new byte[Protocol.MEMORY];readPos=0;readNext();
    }
    private void readNext(){
        if(readPos==Protocol.MEMORY){hardware=readback;desired=hardware.clone();readback=null;busy=false;live=true;attempts=0;status="CONNECTED";ui.changed();armHeartbeat();return;}
        int n=Math.min(Protocol.BLOCK,Protocol.MEMORY-readPos);status="Reading K500 · "+readPos+"/"+Protocol.MEMORY;ui.changed();
        request(Protocol.read(readPos,n),0xbf,r->{
            if(r.data.length<n){failed("Incomplete K500 memory");return;}
            System.arraycopy(r.data,0,readback,readPos,n);readPos+=n;int e=epoch;h.postDelayed(()->{if(epoch==e)readNext();},20);
        });
    }
    /** Desired memory mutated only on owner looper. Same-key moves replace queued edits. */
    void edit(String key,java.util.function.Function<byte[],byte[]> edit,boolean immediate){
        if(!live||busy||desired==null)return;
        if(!pending.containsKey(key)&&pending.size()>=64)return;
        byte[] next=desired.clone();byte[] f;
        try{f=edit.apply(next);}catch(IllegalArgumentException ex){return;}
        if(f==null)return;desired=next;pending.put(key,f);ui.changed();
        if(immediate){if(debounce!=null)h.removeCallbacks(debounce);debounce=null;drain();}
        else if(debounce==null){debounce=()->{debounce=null;drain();};h.postDelayed(debounce,32);}
    }
    private void drain(){
        if(!live||busy||exchange!=null||pending.isEmpty())return;
        Iterator<Map.Entry<String,byte[]>> it=pending.entrySet().iterator();Map.Entry<String,byte[]> e=it.next();byte[] f=e.getValue();it.remove();
        int command=Protocol.u(f[2]);int ack=0xff-command; // native command/ACK family
        request(f,ack,r->{if(live){status="CONNECTED";ui.changed();drain();}});
    }
    private void armHeartbeat(){
        if(heartbeat!=null)h.removeCallbacks(heartbeat);
        int e=epoch;heartbeat=()->{
            if(e!=epoch||!live)return;
            if(exchange==null&&!busy&&pending.isEmpty())request(Protocol.heartbeat(),0xe3,r->{armHeartbeat();drain();});
            else armHeartbeat();
        };h.postDelayed(heartbeat,3200);
    }
    private boolean beginTransaction(){
        if(!live||busy||exchange!=null||!pending.isEmpty())return false;
        live=false;busy=true;if(heartbeat!=null)h.removeCallbacks(heartbeat);status="WORKING";ui.changed();return true;
    }
    boolean recall(int n){
        if(!beginTransaction())return false;recallInternal(n);return true;
    }
    private void recallInternal(int n){
        request(Protocol.recall(n),-1,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)request(Protocol.recallHandshake(),0xc0,x->{if(x.data.length==0||Protocol.u(x.data[0])+1!=n){failed("Recall confirmation mismatch");return;}slot=n;startReadback();});},650);});
    }
    boolean upload(int n,byte[] file){
        final byte[] image;
        try{image=State.slot(file);}catch(IllegalArgumentException ex){return false;}
        if(!beginTransaction())return false;
        status="Sending slot "+n;ui.changed();
        request(Protocol.storeBegin(image),-1,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)storeChunk(n,image,0);},80);});return true;
    }
    private void storeChunk(int n,byte[] image,int off){
        if(off>=image.length){request(Protocol.storeCommit(image,n),0xbc,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)recallInternal(n);},900);});return;}
        status="Sending slot "+n+" · "+off+"/"+image.length;ui.changed();
        request(Protocol.storeChunk(image,off),0xbd,r->storeChunk(n,image,Math.min(off+60,image.length)));
    }
}
