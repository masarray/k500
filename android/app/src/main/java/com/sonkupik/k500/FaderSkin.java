package com.sonkupik.k500;

import android.graphics.*;

/** ArSonMix NativeFaderPanel / MixerHardwareArtwork visual contract, adapted to
 * K500's existing colored cap artwork. Shadows are shared and baked once. */
final class FaderSkin {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private final Matrix matrix=new Matrix();
    private final Shader well=new LinearGradient(0,0,1,0,new int[]{
        0xff080b0d,0xff15191c,0xff272b2e,0xff222629,0xff1c2023,0xff42484b
    },new float[]{0,.09f,.34f,.78f,.94f,1},Shader.TileMode.CLAMP);
    private final Shader top=new LinearGradient(0,0,0,1,0xc6000000,0,Shader.TileMode.CLAMP);
    private final Shader bottom=new LinearGradient(0,0,0,1,0,0x50878f95,Shader.TileMode.CLAMP);
    private final Bitmap shadow=makeShadow();
    private static float erf(float x){
        float a=Math.abs(x),t=1/(1+.3275911f*a);
        float v=1-(((((1.061405429f*t-1.453152027f)*t)+1.421413741f)*t-.284496736f)*t+.254829592f)*t*(float)Math.exp(-a*a);
        return x<0?-v:v;
    }
    private static float coverage(float p,float a,float b,float sigma){
        float s=sigma*1.41421356f;return .5f*(erf((b-p)/s)-erf((a-p)/s));
    }
    private static Bitmap makeShadow(){
        int[] pixels=new int[51*90];
        for(int y=0;y<90;y++)for(int x=0;x<51;x++){
            float cast=.80f*coverage(y+.5f,21,73,5)*coverage(x-11.5f,1,26,5);
            float contact=.67f*coverage(y+.5f,8,54,1.5f)*coverage(x-11.5f,4,23,1.5f);
            pixels[y*51+x]=Math.round(255*(cast+contact*(1-cast)))<<24;
        }
        return Bitmap.createBitmap(pixels,51,90,Bitmap.Config.ARGB_8888);
    }
    private void shader(Shader s,float x,float y,float w,float h){
        matrix.setScale(w,h);matrix.postTranslate(x,y);s.setLocalMatrix(matrix);p.setColor(Color.WHITE);p.setShader(s);
    }
    private void solid(int color){p.setShader(null);p.setColor(color);}
    void pocket(Canvas c,float w,float topY,float bottomY,float sx,float sy){
        float center=w/2,half=w/2*sx;
        // Full swept cap envelope; track length may stretch, cap and lip never do.
        float l=center-half,r=center+half;
        rect.set(l,topY,r,bottomY);shader(well,l,topY,r-l,1);
        c.drawRoundRect(rect,3*sx,3*sy,p);
        int save=c.save();c.clipRect(l+1*sx,topY+1*sy,r-1*sx,bottomY-1*sy);
        shader(top,0,topY,1,6*sy);c.drawRect(l,topY,r,topY+6*sy,p);
        shader(bottom,0,bottomY-3*sy,1,3*sy);c.drawRect(l,bottomY-3*sy,r,bottomY,p);
        c.restoreToCount(save);solid(0x9c080a0c);p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.7f);c.drawRoundRect(rect,3*sx,3*sy,p);p.setStyle(Paint.Style.FILL);
        solid(0xff51565a);c.drawRect(l+3*sx,bottomY-sy,r-3*sx,bottomY,p);
    }
    private static int mix(int a,int b,float f){
        return Color.rgb(Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*f),
                Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*f),
                Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f));
    }
    void slot(Canvas c,float w,float h,float capY,int accent,float sx){
        float l=w/2-2.5f*sx,r=w/2+2.5f*sx;
        solid(0xff030a10);c.drawRect(l,0,r,h,p);
        float start=GraphMath.slotStart(capY,0,h);
        if(start<h){
            float knee=.85f*h;int low=0xff174354,foot=0xff0a222e;
            int light=mix(accent,0xff164959,.44f);
            int first=start<knee?light:mix(low,foot,(start-knee)/(h-knee));
            // Gradient only exists inside the active segment. No stale Figma glow.
            Shader g=start<knee?new LinearGradient(0,start,0,h,new int[]{first,low,foot},
                    new float[]{0,(knee-start)/(h-start),1},Shader.TileMode.CLAMP)
                    :new LinearGradient(0,start,0,h,first,foot,Shader.TileMode.CLAMP);
            p.setShader(g);p.setColor(Color.WHITE);c.drawRect(l,start,r,h,p);
        }
        solid(0x3a80939d);c.drawRect(l,0,l+sx,h,p);
        solid(0xff020508);c.drawRect(r-sx,0,r,h,p);
    }
    void capShadow(Canvas c,float w,float h,float clipLeft,float clipTop,float clipRight,float clipBottom){
        int save=c.save();c.clipRect(clipLeft,clipTop,clipRight,clipBottom);
        rect.set(-12*w/27,0,39*w/27,90*h/54);solid(Color.WHITE);c.drawBitmap(shadow,null,rect,p);c.restoreToCount(save);
    }
}
