package com.sonkupik.k500;

import android.os.Handler;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import java.util.*;
import java.util.function.Consumer;

/** One asynchronous owner of protocol request/response and immutable epoch boundaries. */
final class Session implements BleTransport.Listener {
    interface Ui { void changed(); }
    private final Handler h;private final BleTransport transport;private final Ui ui;
    private final Protocol.Parser parser=new Protocol.Parser();
    private final LinkedHashMap<String,byte[]> pending=new LinkedHashMap<>();
    private final Workspace workspace=new Workspace();
    private byte[] readback;
    private Runnable transaction;
    private int readPos,epoch,slot=0,readRetry;private byte readChecksum;private boolean live,busy;private String status="OFFLINE";
    private Runnable timeout,heartbeat,debounce;private Exchange exchange;
    private BluetoothDevice lastDevice;private boolean reconnectAllowed;private int attempts;
    private static final class Exchange {
        final int expected;final Consumer<Protocol.Reply> done;boolean sent;Protocol.Reply reply;
        Exchange(int e,Consumer<Protocol.Reply>d){expected=e;done=d;}
    }
    Session(Context ctx,Handler handler,Ui u){h=handler;ui=u;transport=new BleTransport(ctx,h,this);}
    boolean live(){return live&&workspace.synced()&&transaction==null;}
    boolean connected(){return live;}
    void preview(byte[] file){workspace.preview(file);ui.changed();}
    byte[] exportPreview(){return workspace.exportPreview();}
    boolean hasPreview(){return workspace.hasPreview();}
    void returnLive(){if(live&&!workspace.synced()) scheduleTransaction(()->syncIdentity(0));}
    boolean busy(){return busy||transaction!=null;}
    BluetoothDevice connectedDevice(){return live?lastDevice:null;}
    String status(){return status;}
    int slot(){return slot;}
    byte[] state(){return workspace.state();}
    int editorGeneration(){return workspace.generation();}
    void connect(BluetoothDevice d){lastDevice=d;reconnectAllowed=true;attempts=0;startConnect();}
    private void startConnect(){clearSession();busy=true;status="CONNECTING";ui.changed();transport.connect(lastDevice);}
    void disconnect(){reconnectAllowed=false;clearSession();transport.close();status="OFFLINE";ui.changed();}
    private void clearSession(){
        epoch++;live=false;busy=false;workspace.detach();readback=null;transaction=null;slot=0;pending.clear();exchange=null;parser.reset();
        if(timeout!=null)h.removeCallbacks(timeout);if(heartbeat!=null)h.removeCallbacks(heartbeat);if(debounce!=null)h.removeCallbacks(debounce);
        timeout=null;heartbeat=null;debounce=null;
    }
    @Override public void status(String s){status=s;ui.changed();}
    @Override public void ready(){
        status="Checking K500";ui.changed();
        request(Protocol.heartbeat(),0xe3,reply->{if(reply.data.length<2||Protocol.u(reply.data[1])!=5){failed("Unsupported K500 version");return;}syncIdentity(0);});
    }
    @Override public void failed(String msg){
        boolean mayRetry=live||busy;clearSession();transport.close();status=msg;ui.changed();
        if(mayRetry&&reconnectAllowed&&lastDevice!=null&&attempts<2&&!msg.startsWith("Unsupported")&&!msg.startsWith("No K500 control channel")){int token=epoch;long delay=1000L<<attempts++;busy=true;status="Retrying K500 · "+msg;ui.changed();h.postDelayed(()->{if(token==epoch&&reconnectAllowed)startConnect();},delay);}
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
    private void syncIdentity(int requiredSlot){
        status="Identifying K500";ui.changed();
        request(Protocol.handshake(),0xc0,r->{
            if(!Protocol.bleIdentity(r.data)){failed("Unsupported K500 identity");return;}
            slot=Protocol.u(r.data[0])+1;
            if(requiredSlot!=0&&slot!=requiredSlot){failed("Recall confirmation mismatch");return;}
            readRetry=0;readChecksum=r.data[19];startReadback();
        });
    }
    private void startReadback(){
        workspace.detach();live=false;busy=true;readback=new byte[Protocol.MEMORY];readPos=0;readNext();
    }
    private void readNext(){
        if(readPos==Protocol.MEMORY){
            if(!Protocol.memoryChecksum(readback,readChecksum)){
                if(readRetry++==0){request(Protocol.handshake(),0xc0,r->{
                    if(!Protocol.bleIdentity(r.data)||Protocol.u(r.data[0])+1!=slot){failed("K500 settings changed during sync");return;}
                    readChecksum=r.data[19];startReadback();
                });return;}
                failed("K500 settings checksum mismatch");return;
            }
            workspace.adopt(readback);readback=null;busy=false;live=true;attempts=0;status="CONNECTED";ui.changed();armHeartbeat();return;}
        int n=Math.min(Protocol.BLE_BLOCK,Protocol.MEMORY-readPos);status="Reading K500 · "+readPos+"/"+Protocol.MEMORY;ui.changed();
        request(Protocol.bleRead(readPos,n),0xbf,r->{
            if(r.data.length<n){failed("Incomplete K500 memory");return;}
            System.arraycopy(r.data,0,readback,readPos,n);readPos+=n;int e=epoch;h.postDelayed(()->{if(epoch==e)readNext();},20);
        });
    }
    /** Desired memory mutated only on owner looper. Same-key moves replace queued edits. */
    void edit(String key,java.util.function.Function<byte[],byte[]> edit,boolean immediate){
        byte[] f;
        try{f=workspace.edit(edit);}catch(IllegalArgumentException ex){return;}
        if(f==null)return;
        // A transport transition never disables local editing. Only a synchronized
        // workspace may originate a write; offline intent is never replayed.
        if(!live()||busy){ui.changed();return;}
        pending.remove(key);pending.put(key,f); // finite semantic key space, latest-value coalescing
        ui.changed();
        if(immediate){if(debounce!=null)h.removeCallbacks(debounce);debounce=null;drain();}
        else if(debounce==null){debounce=()->{debounce=null;drain();};h.postDelayed(debounce,32);}
    }
    boolean linkPreviewEdge(int zone,boolean hp,int freq){
        if(!workspace.hasPreview()||workspace.synced())return false;
        boolean[] applied={false};
        workspace.editLocal(m->applied[0]=OutputProfile.linkEdge(m,zone,hp,freq));
        if(applied[0])ui.changed();return applied[0];
    }
    void editLocalTone(int row,int value){
        if(workspace.editLocal(m->State.setLocalTone(m,row,value)))ui.changed();
    }
    void finishEdits(){if(debounce!=null)h.removeCallbacks(debounce);debounce=null;drain();}
    private void drain(){
        if(!live||busy||exchange!=null)return;
        if(pending.isEmpty()){
            if(transaction!=null){
                Runnable op=transaction;transaction=null;workspace.detach();
                live=false;busy=true;if(heartbeat!=null)h.removeCallbacks(heartbeat);
                status="WORKING";ui.changed();op.run();
            }
            return;
        }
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
    private boolean scheduleTransaction(Runnable op){
        if(!live||busy||transaction!=null)return false;
        transaction=op;workspace.detach();ui.changed();drain();return true;
    }
    boolean recall(int n){
        return scheduleTransaction(()->recallInternal(n));
    }
    private void recallInternal(int n){
        request(Protocol.bleRecall(n),0xfe,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)syncIdentity(n);},250);});
    }
    boolean upload(int n,byte[] file){
        final byte[] image;
        try{image=State.slot(file);}catch(IllegalArgumentException ex){return false;}
        return scheduleTransaction(()->{
            status="Sending slot "+n;ui.changed();
            request(Protocol.storeBegin(image),-1,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)storeChunk(n,image,0);},80);});
        });
    }
    private void storeChunk(int n,byte[] image,int off){
        if(off>=image.length){request(Protocol.storeCommit(image,n),0xbc,r->{int e=epoch;h.postDelayed(()->{if(e==epoch)recallInternal(n);},900);});return;}
        status="Sending slot "+n+" · "+off+"/"+image.length;ui.changed();
        request(Protocol.storeChunk(image,off),0xbd,r->storeChunk(n,image,Math.min(off+60,image.length)));
    }
}
