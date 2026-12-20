package com.sonkupik.k500;

import android.graphics.*;
import java.util.function.*;
import java.util.Locale;

/** Direct manipulations of the same editor workspace used by the mixer.
 * No Android parameter dialogs, extra DSP state, transport calls or waits. */
final class GraphicEditor {
    static final int CROSSOVER=0,COMPRESSOR=1,ROUTING=2,DELAY=3,LEVEL=4,FX_FILTER=5;
    static final int HP=0xfff5c866,LP=0xff54dbe3,CYAN=0xff73edf1,AMBER=0xffffb45d,INK=0xff0a1216;
    static final String[] TYPES={"OFF","BES 12","BW 12","BES 18","BW 18","BES 24","BW 24","LR 24"};
    static final float L=50,T=116,R=665,B=350;
    interface Change {void set(int value,boolean end);}
    static final class Param {
        final String name,unit;final int lo,hi,color;final boolean log;final IntSupplier read;final Change change;
        Param(String name,String unit,int lo,int hi,int color,boolean log,IntSupplier read,Change change){this.name=name;this.unit=unit;this.lo=lo;this.hi=hi;this.color=color;this.log=log;this.read=read;this.change=change;}
        int value(){return read.getAsInt();}
        float fraction(){int v=value();if(log)return GraphMath.clamp((float)(Math.log(Math.max(lo,v)/(double)lo)/Math.log(hi/(double)lo)),0,1);return GraphMath.clamp((v-lo)/(float)Math.max(1,hi-lo),0,1);}
        void at(float f,boolean end){f=GraphMath.clamp(f,0,1);int v=log?(int)Math.round(lo*Math.pow(hi/(double)lo,f)):Math.round(lo+f*(hi-lo));change.set(v,end);}
        String display(){int v=value();if(unit.equals("Hz"))return v>=1000?String.format(Locale.US,"%.2f kHz",v/1000.0):v+" Hz";if(unit.equals("ratio"))return v+":1";if(unit.equals("0.1s"))return String.format(Locale.US,"%.1f s",v/10.0);if(unit.equals("0.5dB"))return String.format(Locale.US,"%.1f dB",v/2.0);return v+(unit.isEmpty()?"":" "+unit);}
    }
    final String title;final int kind;final Param[] params;final Param[] filters;final Runnable back;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path path=new Path();private int drag=-1;
    private float ax=1,ay=1;private final Typeface face;
    GraphicEditor(String title,int kind,Param[] params,Param[] filters,Runnable back,Typeface face){this.title=title;this.kind=kind;this.params=params;this.filters=filters;this.back=back;this.face=face;}
    private void text(Canvas c,String t,float x,float y,float size,int color,Paint.Align align){
        p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(color);p.setTypeface(face);p.setTextSize(size);p.setTextAlign(align);
        int s=c.save();c.scale(ax,ay,x,y);c.drawText(t,x,y-(p.ascent()+p.descent())/2,p);c.restoreToCount(s);
    }
    private void box(Canvas c,float l,float t,float r,float b,int color,float radius){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRoundRect(l,t,r,b,radius*ax,radius*ay,p);}
    private void line(Canvas c,float x,float y,float xx,float yy,int color,float width){p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);c.drawLine(x,y,xx,yy,p);p.setStyle(Paint.Style.FILL);}
    private void dot(Canvas c,float x,float y,int color,String label){int s=c.save();c.scale(ax,ay,x,y);p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,12,p);p.setColor(INK);c.drawCircle(x,y,9,p);p.setStyle(Paint.Style.FILL);c.restoreToCount(s);text(c,label,x,y,9,color,Paint.Align.CENTER);}
    void draw(Canvas c,Viewport vp){
        ax=vp.unit/vp.sx;ay=vp.unit/vp.body;
        box(c,8,59,704,401,0xff182126,7);box(c,712,59,924,401,0xff182126,7);
        box(c,17,66,80,92,0xff29383d,4);text(c,"‹ BACK",48,79,11,0xffe4ecec,Paint.Align.CENTER);
        text(c,title,91,79,16,0xffedf5f6,Paint.Align.LEFT);
        box(c,L,T,R,B,INK,3);
        if(kind==CROSSOVER||kind==FX_FILTER)cross(c);else if(kind==COMPRESSOR)comp(c);else if(kind==DELAY)delay(c);else bars(c);
        text(c,kind==CROSSOVER||kind==FX_FILTER?"Drag HP / LP":kind==COMPRESSOR?"Drag threshold or ratio handle":kind==DELAY?"Drag impulse markers":"Drag level controls",357,384,11,0xff91a6ac,Paint.Align.CENTER);
        for(int i=0;i<params.length;i++)row(c,i);
        if(filters!=null)for(int k=0;k<2;k++)filterButtons(c,k);
    }
    private void grid(Canvas c,int[] f,boolean freq){
        for(int i=0;i<f.length;i++){
            float x=freq?L+(R-L)*GraphMath.frequencyPosition(f[i]):L+(R-L)*i/(f.length-1f);
            line(c,x,T,x,B,0xff26363c,0.8f);String str=freq?(f[i]>=1000?(f[i]/1000)+"k":""+f[i]):""+f[i];
            text(c,str,x,B+13,9,0xffaabbbc,Paint.Align.CENTER);
        }
    }
    private float crossY(double d){return T+(float)GraphMath.clamp((float)-d/48,0,1)*(B-T);}
    private void cross(Canvas c){
        grid(c,new int[]{20,50,100,200,500,1000,2000,5000,10000,20000},true);
        for(int d=0;d>=-48;d-=12){float y=crossY(d);line(c,L,y,R,y,0xff26363c,.8f);text(c,""+d,L-7,y,9,0xffaabbbc,Paint.Align.RIGHT);}
        int h=params[0].value(),l=params[1].value(),ht=filters==null?2:filters[0].value(),lt=filters==null?2:filters[1].value();
        for(int curve=0;curve<3;curve++){
            path.reset();for(int i=0;i<=180;i++){float x=L+(R-L)*i/180;double f=GraphMath.frequency(i/180f),v=(curve!=1?GraphMath.crossover(ht,true,h,f):0)+(curve!=0?GraphMath.crossover(lt,false,l,f):0);float y=crossY(v);if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(curve==2?2.5f:1.4f);p.setColor(curve==0?HP:curve==1?LP:CYAN);c.drawPath(path,p);
        }
        p.setStyle(Paint.Style.FILL);float hx=L+(R-L)*GraphMath.frequencyPosition(h),lx=L+(R-L)*GraphMath.frequencyPosition(l);
        dot(c,hx,T+42,HP,"HP");dot(c,lx,T+72,LP,"LP");
    }
    private float compX(double v){return L+(float)((v+60)/60)*(R-L);}
    private float compY(double v){return B-(float)((v+60)/60)*(B-T);}
    private void comp(Canvas c){
        grid(c,new int[]{-60,-48,-36,-24,-12,0},false);
        for(int d=-60;d<=0;d+=12){float y=compY(d);line(c,L,y,R,y,0xff26363c,.8f);text(c,""+d,L-7,y,9,0xffaabbbc,Paint.Align.RIGHT);}
        text(c,"INPUT · dB",R-4,B+25,9,0xffaabbbc,Paint.Align.RIGHT);
        line(c,L,B,R,T,0xff52626b,1.3f);int th=params[0].value(),ra=params[1].value();
        path.reset();for(int i=0;i<=120;i++){double in=-60+i*.5;float x=compX(in),y=compY(GraphMath.compressor(in,th,ra));if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.8f);p.setColor(AMBER);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        dot(c,compX(th),compY(th),AMBER,"TH");dot(c,R-12,compY(GraphMath.compressor(0,th,ra)),CYAN,"R");
    }
    private void delay(Canvas c){
        grid(c,new int[]{0,10,20,30,40,50},false);
        for(int i=0;i<params.length;i++){float y=T+(B-T)*(i+1)/(params.length+1f),x=L+(R-L)*params[i].fraction();line(c,L,y,R,y,0xff304249,1);line(c,L,y,x,y,params[i].color,2);dot(c,x,y,params[i].color,i==0?"L":"R");}
        text(c,"TIME · ms",R,B+25,9,0xffaabbbc,Paint.Align.RIGHT);
    }
    private void bars(Canvas c){
        int n=params.length;float w=(R-L)/n;
        for(int i=0;i<n;i++){Param v=params[i];float x=L+w*(i+.5f),y=B-(B-T)*v.fraction();box(c,x-20,T,x+20,B,0xff27383f,5);box(c,x-20,y,x+20,B,v.color,5);dot(c,x,y,v.color,"");text(c,v.name,x,B+14,10,0xffaabbbc,Paint.Align.CENTER);text(c,v.display(),x,T-12,13,v.color,Paint.Align.CENTER);}
    }
    private float rowTop(int i){return filters==null?78+i*(Math.min(72,308f/Math.max(1,params.length))):76+i*145;}
    private void row(Canvas c,int i){
        Param v=params[i];float y=rowTop(i);text(c,v.name,724,y+7,11,0xffa9babe,Paint.Align.LEFT);text(c,v.display(),912,y+7,13,v.color,Paint.Align.RIGHT);
        float y2=y+29;line(c,728,y2,908,y2,0xff091116,5);line(c,728,y2,728+180*v.fraction(),y2,v.color,4);dot(c,728+180*v.fraction(),y2,v.color,"");
    }
    private void filterButtons(Canvas c,int k){
        float top=rowTop(k)+49;for(int i=0;i<8;i++){float x=722+(i%4)*49,y=top+(i/4)*29;boolean on=filters[k].value()==i;box(c,x,y,x+45,y+25,on?(k==0?HP:LP):0xff293a40,4);text(c,TYPES[i],x+22.5f,y+12.5f,8,on?INK:0xffd6e3e5,Paint.Align.CENTER);}
    }
    boolean touch(int action,float x,float y){
        if(action==0){
            drag=-1;if(x<87&&y>=59&&y<96){back.run();return true;}
            if(filters!=null&&x>=722&&x<918)for(int k=0;k<2;k++){float top=rowTop(k)+49;if(y>=top&&y<top+58){int i=(int)((y-top)/29)*4+(int)((x-722)/49);if(i>=0&&i<8)filters[k].change.set(i,true);return true;}}
            if(x>=714)for(int i=0;i<params.length;i++){float yy=rowTop(i);if(y>=yy-4&&y<yy+45){drag=i;break;}}
            if(x>=L-15&&x<=R+15&&y>=T-15&&y<=B+15&&drag<0){
                if(kind==CROSSOVER||kind==FX_FILTER){float d0=Math.abs(x-(L+(R-L)*GraphMath.frequencyPosition(params[0].value()))),d1=Math.abs(x-(L+(R-L)*GraphMath.frequencyPosition(params[1].value())));drag=100+(d0<d1?0:1);}
                else if(kind==COMPRESSOR){drag=x>R-55?101:100;}
                else if(kind==DELAY)drag=100+Math.min(params.length-1,Math.max(0,Math.round((y-T)/(B-T)*(params.length+1)-1)));
                else drag=100+Math.min(params.length-1,Math.max(0,(int)((x-L)/(R-L)*params.length)));
            }
        }
        if(action==3){drag=-1;return true;}
        if(drag<0)return true;boolean end=action==1;
        if(drag<100)params[drag].at((x-728)/180,end);
        else {int i=drag-100;Param v=params[i];
            if(kind==CROSSOVER||kind==FX_FILTER)v.change.set(Math.max(v.lo,Math.min(v.hi,GraphMath.frequency((x-L)/(R-L)))),end);
            else if(kind==COMPRESSOR&&i==0)v.change.set(Math.round(GraphMath.clamp((x-L)/(R-L)*60-60,v.lo,v.hi)),end);
            else if(kind==COMPRESSOR){double th=params[0].value(),out=(B-y)/(B-T)*60-60;v.change.set((int)GraphMath.clamp((float)Math.round((-th)/Math.max(.001,out-th)),1,100),end);}
            else if(kind==DELAY)v.at((x-L)/(R-L),end);else v.at((B-y)/(B-T),end);
        }
        if(end)drag=-1;return true;
    }
}
