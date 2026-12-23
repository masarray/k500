package com.sonkupik.k500;

import java.util.Arrays;
import static com.sonkupik.k500.Protocol.*;

/** Memory image is the only mutable intent source; all other bytes remain untouched. */
final class State {
    static final int[] EQ_IDS={0,1,2,3,5,7,8,9,10};
    static final int[] EQ_OFF={0xe7,0x119,0x14b,0x16e,0x1b4,0x1e6,0x218,0x24a,0x263};
    static final int[] EQ_COUNTS={10,10,7,7,5,5,5,5,5};
    static final String[] EQ_NAMES={"MIC A","MIC B","MUSIC","MAIN","SURROUND","CENTER","SUB","REVERB","ECHO"};
    static final int[] VOLUME_OFF={0,1,2,0x1c,0x30,0x44,0x58};
    static int fileOff(int f){if(f>=8&&f<=0x96)return f-8;if(f>=0x98&&f<=0xef)return f-9;throw new IllegalArgumentException("scalar offset "+f);}
    static int file(byte[] m,int f){return u(m[fileOff(f)]);}
    static int file16(byte[] m,int f){return u16(m,fileOff(f));}
    static void put(byte[]m,int f,int v){m[fileOff(f)]=(byte)v;}
    static void putFile16(byte[]m,int f,int v){put16(m,fileOff(f),v);}
    static byte[] music(byte[]m){
        int max=clamp(u(m[4]),0,84);
        return frame(2,Math.min(clamp(u(m[0]),0,84),max),u(m[3]),max,u(m[6]),u(m[0x16]),u(m[0x17]),u(m[0x18]),u(m[0x19]),u(m[0x1a]),u(m[9]),u(m[5]));
    }
    // Native Android 3.20 CMD 02 has no desktop compatibility tail.
    // Vendor PARAM2 ordinal layout: 143 byte scalars, then 44 LE16 scalars.
    static int toneRaw(byte[] m,int row){
        if(row==0)return u(m[5]);
        if(row<1||row>4)throw new IllegalArgumentException("tone row");
        return u16(m,0xdf+2*(row-1));
    }
    static boolean toneValid(int row,int raw){
        return row==0?raw>=0&&raw<=41:row==3?raw>=80&&raw<=8000:row>=1&&row<=4&&raw>=0&&raw<=240;
    }
    static float tonePosition(int row,int raw){
        if(row==3)return GraphMath.clamp((float)(Math.log(Math.max(80,raw)/80.0)/Math.log(100)),0,1);
        return GraphMath.clamp(raw/(row==0?41f:240f),0,1);
    }
    static int toneAt(int row,float position){
        float t=GraphMath.clamp(position,0,1);
        if(row==3)return clamp((int)Math.round(8*Math.pow(100,t))*10,80,8000);
        return Math.round(t*(row==0?41:240));
    }
    static byte[] setGate(byte[] m,int raw){
        if(!toneValid(0,raw))throw new IllegalArgumentException("gate");
        m[5]=(byte)raw;return music(m);
    }
    static byte[] setBass(byte[] m,int raw){
        if(!toneValid(1,raw))throw new IllegalArgumentException("bass");
        put16(m,0xdf,raw);return frame(0x0c,2,0,raw&255,raw>>8,9);
    }
    // These fields are confirmed in the native preset/READ layout, but no
    // immediate WRITE selector is verified. Only the local editor may mutate them.
    static void setLocalTone(byte[] m,int row,int raw){
        if(row<2||row>4||!toneValid(row,raw))throw new IllegalArgumentException("local tone");
        put16(m,0xdf+2*(row-1),raw);
    }
    static byte[] mic(byte[]m){
        int max=clamp(u(m[0xb]),0,84);
        return frame(5,Math.min(clamp(u(m[1]),0,84),max),u(m[0xa]),max,u(m[0xe]),u(m[0x1b]),0,u(m[0xc]),u(m[0xd]),u(m[0xf]),u(m[0x10]),u(m[0x11]),u(m[0x12]),0);
    }
    static byte[] effect(byte[]m){return frame(9,u(m[2]),u(m[0x15]));}
    static final int OUTPUT_MIN_HALF_DB=-75,OUTPUT_MAX_HALF_DB=24,OUTPUT_ZERO_RAW=75,OUTPUT_MAX_RAW=OUTPUT_ZERO_RAW+OUTPUT_MAX_HALF_DB;
    static byte[] setVolume(byte[]m,int strip,double value){
        if(strip<0||strip>6)throw new IllegalArgumentException();
        if(strip<3){int ceiling=strip==0?u(m[4]):strip==1?u(m[0xb]):84;m[strip]=(byte)clamp((int)Math.round(value),0,Math.min(ceiling,84));return strip==0?music(m):strip==1?mic(m):effect(m);}
        int off=VOLUME_OFF[strip];int raw=clamp((int)Math.round(value*2),OUTPUT_MIN_HALF_DB,OUTPUT_MAX_HALF_DB)+OUTPUT_ZERO_RAW;
        int delta=raw-clamp(u(m[off]),0,OUTPUT_MAX_RAW);
        m[off]=(byte)raw;
        if(strip<5)m[off+2]=(byte)clamp(clamp(u(m[off+2]),0,OUTPUT_MAX_RAW)+delta,0,OUTPUT_MAX_RAW);
        return output(m,strip-3);
    }
    static double volume(byte[]m,int strip){return strip<3?u(m[strip]):(u(m[VOLUME_OFF[strip]])-75)/2.0;}
    static int outputBase(int zone){return new int[]{0x24,0x38,0x4c,0x60}[zone];}
    static byte[] output(byte[]m,int zone){
        int base=outputBase(zone);byte[] body=new byte[37];body[0]=0x0e;body[1]=(byte)new int[]{0,2,4,5}[zone];
        for(int i=0;i<35;i++)body[i+2]=(byte)file(m,base+i);
        int delay=new int[]{0xd4,0xd8,0xdc,0xde}[zone];
        put16(body,18,file16(m,delay+(zone==1?2:0)));
        if(zone<2)put16(body,20,file16(m,delay+(zone==1?0:2)));
        return frame(body);
    }
    static byte[] reverb(byte[]m){
        byte[] b=new byte[16];b[0]=0x0b;for(int i=0;i<6;i++)b[i+1]=(byte)file(m,0x74+i);
        put16(b,7,file16(m,0xc0));put16(b,9,file16(m,0xc2));put16(b,11,file16(m,0xc8));put16(b,13,file16(m,0xca));b[15]=(byte)file(m,0x7a);return frame(b);
    }
    static byte[] echo(byte[]m){
        byte[] b=new byte[23];b[0]=0x0d;for(int i=0;i<9;i++)b[i+1]=(byte)file(m,0x7a+i);
        int[] os={0xc4,0xc6,0xcc,0xce,0xd0};for(int i=0;i<5;i++)put16(b,10+i*2,file16(m,os[i]));
        for(int i=0;i<3;i++)b[20+i]=(byte)file(m,0xd2+i);return frame(b);
    }
    static int eqOffset(int section,int band){if(section<0||section>=EQ_OFF.length||band<0||band>=EQ_COUNTS[section])throw new IllegalArgumentException();return EQ_OFF[section]+band*5;}
    static int hz(byte[]m,int s,int b){return u16(m,eqOffset(s,b));}
    static int q(byte[]m,int s,int b){return u(m[eqOffset(s,b)+2]);}
    static int gain(byte[]m,int s,int b){int p=eqOffset(s,b);return ((u(m[p+3])&128)!=0?-1:1)*u(m[p+4]);}
    static int type(byte[]m,int s,int b){return u(m[eqOffset(s,b)+3])&0x30;}
    static byte[] setEq(byte[]m,int s,int b,int hz,int q,int gain){
        int p=eqOffset(s,b);hz=clamp(hz,20,20000);q=clamp(q,1,250);gain=clamp(gain,-240,240);int t=type(m,s,b);
        byte[] f=eq(EQ_IDS[s],b,hz,q,t,gain);put16(m,p,hz);m[p+2]=(byte)q;m[p+3]=(byte)(t|(gain<0?128:0));m[p+4]=(byte)Math.abs(gain);return f;
    }
    private static final int[] BYPASS_INDEX={0,0,0,1,1,1,1,2,2},BYPASS_MASK={0x60,0x60,0x80,1,4,16,64,1,2};
    // Native active-low EQ enable bits; MIC A and B intentionally share the mask.
    static boolean eqBypassed(byte[]m,int s){int mask=BYPASS_MASK[s];return (u(m[0x27d+BYPASS_INDEX[s]])&mask)!=mask;}
    static byte[] bypass(byte[]m,int s){
        int p=0x27d+BYPASS_INDEX[s],mask=BYPASS_MASK[s];m[p]=(byte)(eqBypassed(m,s)?u(m[p])|mask:u(m[p])&~mask);
        return frame(0x0f,0x40,u(m[0x27d]),u(m[0x27e]),u(m[0x27f]),2);
    }
    static int[] fileEq={0xf0,0x150,0x1b0,0x1f8,0x240,0x288,0x2c0,0x2f8,0x330,0x368,0x3a0,0x3d8,0x410};
    static int[] slotEq={0xe7,0x119,0x14b,0x16e,0x191,0x1b4,0x1cd,0x1e6,0x1ff,0x218,0x231,0x24a,0x263};
    static int[] count={10,10,7,7,7,5,5,5,5,5,5,5,5};
    static byte[] slot(byte[] preset){
        if(preset.length!=FILE)throw new IllegalArgumentException("Invalid .k500 size");
        int sum=0;for(byte b:preset)sum+=u(b);if((sum&255)!=0)throw new IllegalArgumentException("Invalid .k500 checksum");
        if(u(preset[0x1b])>7||u(preset[0x1c])>7||u(preset[0x23])>4||u(preset[0x94])>1)throw new IllegalArgumentException("Invalid scalar");
        byte[] out=new byte[SLOT];System.arraycopy(preset,8,out,0,0x8f);System.arraycopy(preset,0x98,out,0x8f,0x58);
        for(int i=0;i<count.length;i++)for(int b=0;b<count[i];b++){
            int src=fileEq[i]+2+b*8,dst=slotEq[i]+b*5;
            int raw=u16(preset,src),freq=u16(preset,src+2),q=u16(preset,src+4),g=(short)u16(preset,src+6);
            int t=raw<=3?0:raw==0x100?16:raw==0x200?32:-1;
            if(t<0||freq<20||freq>20000||q<1||q>250||Math.abs(g)>240)throw new IllegalArgumentException("Invalid PEQ native range");
            put16(out,dst,freq);out[dst+2]=(byte)q;out[dst+3]=(byte)(t|(g<0?128:0));out[dst+4]=(byte)Math.abs(g);
        }
        System.arraycopy(preset,0x44c,out,0x27c,4);System.arraycopy(preset,0x454,out,0x280,16);
        return out;
    }
    /** Round-trip native editor fields into the original PC preset template,
     * retaining unknown metadata, raw equivalent filter types, and checksum. */
    static byte[] exportPreview(byte[] donor,byte[] memory){
        byte[] original=slot(donor),out=donor.clone();
        if(memory.length!=MEMORY)throw new IllegalArgumentException("Invalid memory");
        System.arraycopy(memory,0,out,8,0x8f);
        System.arraycopy(memory,0x8f,out,0x98,0x58);
        for(int i=0;i<count.length;i++)for(int b=0;b<count[i];b++){
            int src=fileEq[i]+2+b*8,dst=slotEq[i]+b*5;
            int t=u(memory[dst+3])&0x30;
            if(t!=(u(original[dst+3])&0x30))put16(out,src,t==16?0x100:t==32?0x200:0);
            put16(out,src+2,u16(memory,dst));put16(out,src+4,u(memory[dst+2]));
            put16(out,src+6,((u(memory[dst+3])&128)!=0?-1:1)*u(memory[dst+4]));
        }
        // Primary output filter footers mirror edited native scalar fields for Desktop import.
        // Do not normalize donor fields or touch unverified Alt data.
        int[] primary={3,5,7,9};
        for(int z=0;z<4;z++)for(int edge=0;edge<2;edge++){
            int field=0xa0+8*z+4*edge,type=0x2c+0x14*z+2*edge;
            int foot=fileEq[primary[z]]+2+count[primary[z]]*8+(edge==0?8:0);
            if(file16(memory,field)!=file16(original,field))put16(out,foot+2,file16(memory,field));
            int code=u(memory[type]);
            if(code!=u(original[type])&&code>=1&&code<=7)put16(out,foot,(edge==0?0x400:0x300)|code);
        }
        System.arraycopy(memory,0x27c,out,0x44c,4);
        System.arraycopy(memory,0x280,out,0x454,16);
        int sum=0;for(byte b:out)sum+=u(b);out[0x475]=(byte)(u(out[0x475])-sum);
        if(!Arrays.equals(slot(out),Arrays.copyOf(memory,SLOT)))throw new IllegalArgumentException("Preview has non-exportable device bytes");
        return out;
    }
    static byte[] preview(byte[]p){return Arrays.copyOf(slot(p),MEMORY);}
}
