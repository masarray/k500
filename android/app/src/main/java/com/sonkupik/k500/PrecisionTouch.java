package com.sonkupik.k500;

/** Allocation-free relative touch axis. Physical motion is measured in uniform
 * design units; slow movement is attenuated, fast movement approaches 1:1.
 * The velocity envelope is smoothed, not the committed endpoint: no delayed
 * animation or release snap, and no overshoot or accumulated edge debt. */
final class PrecisionTouch {
    private float last, position, origin, speed, scale, lo, hi;
    private long time;
    private boolean active;
    void begin(float finger,float value,float scale,float lo,float hi,long time){
        this.last=this.origin=finger;this.position=value;this.scale=Math.max(.001f,scale);
        this.lo=lo;this.hi=hi;this.time=time;speed=0;active=false;
    }
    float move(float finger,long now){
        float delta=finger-last;
        long dt=Math.max(1,Math.min(80,now-time));
        time=now;last=finger;
        if(delta==0)return position;
        if(!active){
            float travel=(finger-origin)*scale;
            if(Math.abs(travel)<=2f)return position;
            delta=(travel-Math.copySign(2f,travel))/scale;active=true;
        }
        float instantaneous=Math.abs(delta)*scale/dt;
        speed+=(instantaneous-speed)*(dt/(dt+18f));
        // Immediate acceleration on a fast sweep, gentle deceleration.
        float v=Math.max(speed,instantaneous*.65f);
        float gain=.32f+.68f*Math.min(1,v/.85f);
        position=Math.max(lo,Math.min(hi,position+delta*gain));
        return position;
    }
    float position(){return position;}
    boolean moved(){return active;}
}
