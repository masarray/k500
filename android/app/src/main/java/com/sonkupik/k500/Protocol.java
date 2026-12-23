package com.sonkupik.k500;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

/** Native BT command framing from K500Frame / K500Protocol. No Android dependencies. */
final class Protocol {
    static final int MEMORY=939, BLOCK=58, BLE_BLOCK=52, SLOT=656, FILE=1144;
    static int u(byte b){return b&255;}
    static int u16(byte[] b,int p){return u(b[p])|(u(b[p+1])<<8);}
    static void put16(byte[] b,int p,int v){b[p]=(byte)v;b[p+1]=(byte)(v>>8);}
    static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    static byte[] bytes(int... vs){byte[] b=new byte[vs.length];for(int i=0;i<b.length;i++)b[i]=(byte)vs[i];return b;}
    static byte[] frame(int... body){return frame(bytes(body));}
    static byte[] frame(byte[] body){
        if(body.length<1||body.length>255)throw new IllegalArgumentException("frame length");
        byte[] b=new byte[body.length+3]; b[0]=(byte)0xaa;b[1]=(byte)body.length;
        System.arraycopy(body,0,b,2,body.length);int sum=body.length;
        for(byte x:body)sum+=u(x);b[b.length-1]=(byte)-sum;return b;
    }
    static byte[] heartbeat(){return frame(0x1c);}
    static byte[] handshake(){return frame(0x3f);}
    static byte[] read(int off,int len){
        if(off<0||len<1||len>BLOCK||off+len>MEMORY)throw new IllegalArgumentException("read range");
        return frame(0x40,off&255,off>>8,len,0,0x63);
    }
    // Manufacturer Android K500 3.20 uses BLE-specific short reads and
    // fixed 20/40-byte zero-padded writes, not the desktop SPP read suffix.
    static byte[] bleRead(int off,int len){
        if(off<0||len<1||len>BLE_BLOCK||off+len>MEMORY)throw new IllegalArgumentException("BLE read range");
        return frame(0x40,off&255,off>>8,len,0);
    }
    static byte[] bleRecall(int slot){
        if(slot<1||slot>10)throw new IllegalArgumentException("slot");
        return frame(1,slot-1);
    }
    static boolean namedK500(String name){String n=name.toUpperCase(java.util.Locale.ROOT);return n.contains("K500")||n.equals("KTV")||n.startsWith("KTV_BLE")||n.startsWith("KTV BLE");}
    static int bleChunkLength(int remaining,int payload){
        if(remaining<=0||payload<20)throw new IllegalArgumentException("BLE payload");
        return Math.min(remaining,payload>=40?40:20);
    }
    static byte[] blePacket(byte[] frame,int off,int payload){
        int n=bleChunkLength(frame.length-off,payload);
        byte[] packet=new byte[n>20?40:20];System.arraycopy(frame,off,packet,0,n);return packet;
    }
    static boolean bleIdentity(byte[] data){
        return data.length>=22&&u(data[0])<10&&u(data[1])==23&&u(data[2])==1&&u(data[3])==2&&u(data[4])==5
                &&u16(data,17)==MEMORY&&data[20]==0&&data[21]==0;
    }
    static boolean memoryChecksum(byte[] data,byte expected){
        int sum=u(expected);for(byte x:data)sum+=u(x);return (sum&255)==0;
    }
    static byte[] recall(int slot){if(slot<1||slot>10)throw new IllegalArgumentException();return frame(1,slot-1,3);}
    static byte[] recallHandshake(){return frame(0x3f,0,3);}
    static byte[] eq(int section,int band,int hz,int q,int type,int gain){
        if(section<0||section>10||band<0||band>9||hz<20||hz>20000||q<1||q>250||
                (type!=0&&type!=16&&type!=32)||Math.abs(gain)>240)throw new IllegalArgumentException("PEQ range");
        return frame(3,section,band,hz&255,hz>>8,q,type|(gain<0?128:0),Math.abs(gain),section==2?0x60:0);
    }
    static byte[] storeBegin(byte[] image){if(image.length!=SLOT)throw new IllegalArgumentException();
        int sum=0;for(byte b:image)sum+=u(b);return frame(0x41,0x90,2,-sum,0,0,0,0);}
    static byte[] storeChunk(byte[] image,int off){
        int n=Math.min(60,image.length-off);if(image.length!=SLOT||off<0||n<1)throw new IllegalArgumentException();
        byte[] body=new byte[n+9];body[0]=0x42;put16(body,1,off);put16(body,3,n);System.arraycopy(image,off,body,5,n);return frame(body);
    }
    static byte[] storeCommit(byte[] image,int slot){
        if(image.length!=SLOT||slot<1||slot>10)throw new IllegalArgumentException();
        return frame(0x43,slot-1,0,56,0,u(image[600]),u(image[601]));
    }
    static final class Reply { final int cmd;final byte[] data;Reply(int c,byte[] d){cmd=c;data=d;} }
    /** The established K500 reply parser uses 55 len16LE body checksum for USB and BT.
        Bounded ring-like accumulation; never blocks on incomplete notifications. */
    static final class Parser {
        private final byte[] b=new byte[4100]; private int used;
        void reset(){used=0;}
        List<Reply> feed(byte[] input){
            List<Reply> out=new ArrayList<>();
            for(byte value:input){
                if(used==0 && u(value)!=0x55)continue;
                if(used==b.length){used=0;if(u(value)!=0x55)continue;}
                b[used++]=value;
                parse(out);
            }return out;
        }
        private void parse(List<Reply> out){
            while(used>=3){
                if(u(b[0])!=0x55){discard(1);continue;}
                int len=u16(b,1);
                if(len<1||len>4096){discard(1);continue;}
                int total=len+4;if(used<total)return;
                int sum=0;for(int i=1;i<total;i++)sum+=u(b[i]);
                if((sum&255)==0){out.add(new Reply(u(b[3]),Arrays.copyOfRange(b,4,total-1)));discard(total);}
                else discard(1);
            }
        }
        private void discard(int n){used-=n;System.arraycopy(b,n,b,0,used);while(used>0&&u(b[0])!=0x55){used--;System.arraycopy(b,1,b,0,used);}}
    }
}
