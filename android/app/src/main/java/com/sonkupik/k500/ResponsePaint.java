package com.sonkupik.k500;

import android.graphics.*;
import java.util.HashMap;

/** Shared gradient response renderer. One reusable path and normalized
 * shaders; all luminous strokes are bounded GPU draws, no blur/layers. */
final class ResponsePaint {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Matrix matrix=new Matrix();
    private final HashMap<Integer,LinearGradient> gradients=new HashMap<>();
    private final float[] total=new float[181],work=new float[181],hi=new float[181],lo=new float[181];
    private static final int N=180;
    private static final float[] FREQ=new float[N+1];
    static {for(int i=0;i<=N;i++)FREQ[i]=(float)(20*Math.pow(1000,i/(double)N));}
    float[] total(){java.util.Arrays.fill(total,0);return total;}
    float[] work(){return work;}
    static float frequency(int i){return FREQ[i];}
    private void color(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void gradient(int col,float zero,float extreme,int alpha){
        int base=col&0xffffff;
        LinearGradient g=gradients.get(base);
        if(g==null){g=new LinearGradient(0,0,0,1,new int[]{base,base|0x56000000,base|0xff000000},new float[]{0,.35f,1},Shader.TileMode.CLAMP);gradients.put(base,g);}
        matrix.setScale(1,extreme-zero);matrix.postTranslate(0,zero);g.setLocalMatrix(matrix);
        p.setColor(Color.WHITE);p.setAlpha(alpha);p.setShader(g);
    }
    private void shape(float[] a,float l,float r,float zero,float scale,boolean close){
        path.reset();for(int i=0;i<a.length;i++){float x=l+(r-l)*i/(a.length-1),y=zero-a[i]*scale;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}if(close){path.lineTo(r,zero);path.lineTo(l,zero);path.close();}
    }
    void area(Canvas c,float[] a,float l,float t,float r,float b,float zero,float scale,int col,int alpha){
        float min=zero,max=zero;for(float v:a){float y=zero-v*scale;min=Math.min(min,y);max=Math.max(max,y);}
        shape(a,l,r,zero,scale,true);p.setStyle(Paint.Style.FILL);
        if(min<zero-.05f){int s=c.save();c.clipRect(l,t,r,zero);gradient(col,zero,Math.max(t,min),alpha);c.drawPath(path,p);c.restoreToCount(s);}
        if(max>zero+.05f){int s=c.save();c.clipRect(l,zero,r,b);gradient(col,zero,Math.min(b,max),alpha);c.drawPath(path,p);c.restoreToCount(s);}
        p.setShader(null);p.setAlpha(255);
    }
    void glow(Canvas c,float[] a,float l,float r,float zero,float scale,int col){
        shape(a,l,r,zero,scale,false);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        int rgb=col&0xffffff;p.setColor(rgb|0x0c000000);p.setStrokeWidth(10);c.drawPath(path,p);
        p.setColor(rgb|0x26000000);p.setStrokeWidth(5.5f);c.drawPath(path,p);
        p.setColor(col);p.setStrokeWidth(2.6f);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
    }
    void crossover(Canvas c,float l,float t,float r,float b,int hpType,int hp,int lpType,int lp){
        float scale=(b-t)/48f;int s=c.save();c.clipRect(l,t,r,b);color(0xff0a1115);c.drawRect(l,t,r,b,p);
        for(int i=0;i<=N;i++){float f=FREQ[i];hi[i]=(float)GraphMath.crossover(hpType,true,hp,f);lo[i]=(float)GraphMath.crossover(lpType,false,lp,f);total[i]=hi[i]+lo[i];}
        area(c,hi,l,t,r,b,t,scale,GraphicEditor.HP,100);area(c,lo,l,t,r,b,t,scale,GraphicEditor.LP,100);
        // Combined pass-band lit toward the response, not mistaken for attenuation.
        shape(total,l,r,t,scale,false);path.lineTo(r,b);path.lineTo(l,b);path.close();
        gradient(0xff54dbe3,b,t,51);c.drawPath(path,p);
        p.setShader(null);p.setAlpha(255);p.setStyle(Paint.Style.FILL);c.restoreToCount(s);
    }
    void crossoverLine(Canvas c,float l,float t,float r,float b){
        int s=c.save();c.clipRect(l,t,r,b+2);glow(c,total,l,r,t,(b-t)/48f,0xff99f3f5);c.restoreToCount(s);
    }
    /** All outputs share the same axes; only selected curve has luminous emphasis. */
    void outputCurve(Canvas c,float l,float t,float r,float b,float[] a,int col,boolean selected){
        int s=c.save();c.clipRect(l,t-3,r,b+3);float scale=(b-t)/60f;
        shape(a,l,r,t,scale,false);path.lineTo(r,b);path.lineTo(l,b);path.close();
        p.setStyle(Paint.Style.FILL);gradient(col,b,t,selected?OutputProfile.ACTIVE_FILL_ALPHA:OutputProfile.INACTIVE_FILL_ALPHA);c.drawPath(path,p);
        p.setShader(null);p.setAlpha(255);shape(a,l,r,t,scale,false);
        p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        int rgb=col&0xffffff;
        if(selected){p.setColor(rgb|0x29000000);p.setStrokeWidth(11);c.drawPath(path,p);
            p.setColor(rgb|0x78000000);p.setStrokeWidth(6.5f);c.drawPath(path,p);}
        p.setColor(OutputProfile.strokeColor(col,selected));
        p.setStrokeWidth(selected?3.8f:1.4f);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);c.restoreToCount(s);
    }
}
