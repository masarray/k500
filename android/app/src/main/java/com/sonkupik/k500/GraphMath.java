package com.sonkupik.k500;

/** Shared graphical coordinate and response contracts. All functions are pure. */
final class GraphMath {
    static double delayMetres(int ms){return ms*.343;}
    static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
    static float slotStart(float thumb,float top,float bottom){return clamp(thumb,top,bottom);}
    static float frequencyPosition(int hz){return (float)(Math.log(Math.max(20,hz)/20.0)/Math.log(1000));}
    static int frequency(float position){return (int)Math.round(20*Math.pow(1000,clamp(position,0,1)));}
    static float faderY(int strip,double value){
        if(strip<3)return 331-(float)clamp((float)value,0,84)*200/84;
        return value>=0?198-(float)clamp((float)value,0,State.OUTPUT_MAX_HALF_DB/2f)*67/(State.OUTPUT_MAX_HALF_DB/2f):198-(float)clamp((float)value,-37.5f,0)*133/37.5f;
    }
    static double faderValue(int strip,float y){
        if(strip<3)return clamp((331-y)*84/200,0,84);
        return y<=198?clamp((198-y)*(State.OUTPUT_MAX_HALF_DB/2f)/67,0,State.OUTPUT_MAX_HALF_DB/2f):clamp((198-y)*37.5f/133,-37.5f,0);
    }
    static double compressor(double input,double threshold,double ratio){
        ratio=Math.max(1,ratio);double knee=4;
        if(input<=threshold-knee/2)return input;
        if(input>=threshold+knee/2)return threshold+(input-threshold)/ratio;
        double u=(input-(threshold-knee/2))/knee,hard=threshold+(input-threshold)/ratio;
        return input+(hard-input)*u*u*(3-2*u);
    }
    static double crossover(int type,boolean highPass,double cut,double f){
        if(type<=0||type>7)return 0;
        int order=type<=2?2:type<=4?3:4;
        double r=highPass?Math.max(1,cut)/Math.max(1,f):Math.max(1,f)/Math.max(1,cut),m;
        if(type==7)m=1/(1+Math.pow(r,4));
        else if(type%2==0)m=1/Math.sqrt(1+Math.pow(r,2*order));
        else{
            double[] co=order==4?new double[]{105,105,45,10,1}:order==3?new double[]{15,15,6,1}:new double[]{3,3,1};
            double xx=r*(order==4?2.113917674904216:order==3?1.7556723686812106:1.3616541287161308),re=0,im=0;
            for(int i=0;i<co.length;i++){double z=co[i]*Math.pow(xx,i);re+=z*Math.cos(i*Math.PI/2);im+=z*Math.sin(i*Math.PI/2);}
            m=co[0]/Math.max(1e-12,Math.hypot(re,im));
        }
        return 20*Math.log10(Math.max(1e-12,m));
    }
}
