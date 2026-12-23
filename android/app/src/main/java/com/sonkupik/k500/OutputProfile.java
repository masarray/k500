package com.sonkupik.k500;

import java.util.Arrays;

/** Display aliases never change channel IDs, protocol selectors or routing. */
final class OutputProfile {
    static final String[] PHYSICAL={"MAIN","SURROUND","CENTER","SUB"};
    static final String[] FOUR_WAY={"HIGH","MID","LOW","SUB"};
    static final int[] COLORS={0xff4ba7ff,0xff42e7ba,0xffff9253,0xfff4d959};
    static final String[] PRESETS={"PRO4_2.5K.k500","PRO4_3.0K.k500","PRO4_4.0K.k500"};
    static final String[] LABELS={"LR24 · 35 / 90 / 250 / 2500 Hz","LR24 · 40 / 100 / 300 / 3000 Hz","LR24 · 45 / 110 / 350 / 4000 Hz"};
    // UI view only: neither mode can mutate native memory or send a packet.
    static boolean showCurve(boolean dlms,int selected,int zone){return dlms||zone==selected;}
    static int rowZone(boolean dlms,int row){return dlms?3-row:row;}
    static boolean showPresetMenu(boolean dlms){return dlms;}
    static final int ACTIVE_STROKE_ALPHA=255, INACTIVE_STROKE_ALPHA=76;
    static final int ACTIVE_FILL_ALPHA=86, INACTIVE_FILL_ALPHA=22;
    static int strokeColor(int col,boolean selected){
        int rgb=col&0xffffff;
        if(selected){int r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;
            rgb=((r+(255-r)/3)<<16)|((g+(255-g)/3)<<8)|(b+(255-b)/3);}
        return ((selected?ACTIVE_STROKE_ALPHA:INACTIVE_STROKE_ALPHA)<<24)|rgb;
    }
    static boolean pro(byte[] memory){return memory!=null&&memory.length>=0x290&&memory[0x280]==80&&memory[0x281]==82&&memory[0x282]==79&&memory[0x283]==52&&memory[0x284]==32;}
    static String name(byte[] memory,int zone){return (pro(memory)?FOUR_WAY:PHYSICAL)[zone];}
    static int rowZone(byte[] memory,int row){return pro(memory)?3-row:row;}
    static int cutoffField(int zone,boolean hp){return 0xa0+zone*8+(hp?0:4);}
    static int typeOffset(int zone,boolean hp){return 0x2c+zone*0x14+(hp?0:2);}
    // For a matching LR24 internal edge, preview may update adjacent band atomically.
    static boolean linkEdge(byte[] m,int zone,boolean hp,int requested){
        int other=zone+(hp?1:-1);
        if(!pro(m)||other<0||other>3)return false;
        int a=cutoffField(zone,hp),b=cutoffField(other,!hp);
        if(Protocol.u(m[typeOffset(zone,hp)])!=7||Protocol.u(m[typeOffset(other,!hp)])!=7||State.file16(m,a)!=State.file16(m,b))return false;
        int lower=State.file16(m,cutoffField(hp?other:zone,true));
        int upper=State.file16(m,cutoffField(hp?zone:other,false));
        if(lower>=upper-1)return false;
        int f=Math.max(lower+1,Math.min(upper-1,requested));
        State.putFile16(m,a,f);State.putFile16(m,b,f);return true;
    }
    static final class Curves {
        final float[][] values=new float[4][181];
        final int[][] keys=new int[4][4];
        Curves(){for(int[] k:keys)Arrays.fill(k,-1);}
        float[] get(byte[] m,int z){
            int ht=Protocol.u(m[typeOffset(z,true)]),lt=Protocol.u(m[typeOffset(z,false)]);
            int h=State.file16(m,cutoffField(z,true)),l=State.file16(m,cutoffField(z,false));
            int[] k=keys[z];float[] a=values[z];
            if(k[0]!=ht||k[1]!=h||k[2]!=lt||k[3]!=l){
                k[0]=ht;k[1]=h;k[2]=lt;k[3]=l;
                for(int i=0;i<a.length;i++){double f=20*Math.pow(1000,i/(double)(a.length-1));a[i]=(float)(GraphMath.crossover(ht,true,h,f)+GraphMath.crossover(lt,false,l,f));}
            }
            return a;
        }
    }
}
