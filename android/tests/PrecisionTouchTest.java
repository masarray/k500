package com.sonkupik.k500;
final class PrecisionTouchTest {
    private static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args){
        PrecisionTouch a=new PrecisionTouch();
        a.begin(180,60,1,0,100,0);
        check(a.move(180,10)==60,"no jump on down");
        check(a.move(181,20)==60,"jitter");
        check(a.move(179,30)==60,"jitter reversal");
        float p=a.move(184,50);check(p>60&&p<63,"relative fine movement");
        check(a.move(184,60)==p,"release no snap");
        a.begin(300,p,1,0,100,60);
        check(a.move(300,65)==p,"pointer rebase");
        check(a.move(1000,75)==100,"clamp");
        check(a.move(980,85)<100,"no edge debt");
        a.begin(0,50,1,0,100,0);float slow=a.move(20,80);
        a.begin(0,50,1,0,100,0);float fast=a.move(20,10);
        check(fast>slow,"adaptive speed");
        check(fast<=68,"no overshoot");
        a.begin(10,120*(float)Math.log(10),1,0,120*(float)Math.log(250),0);
        float q=a.move(10,1);
        check(Math.round((float)Math.exp(q/120))==10,"pinch start");
        float wider=a.move(70,16);
        check(wider>q,"outward increases Q");
        check(a.move(-30,32)<wider,"inward decreases Q");
        a.begin(0,30,2,0,100,0);check(a.move(1,10)==30,"scale normalized deadband");
        System.out.println("Precision touch: relative acquisition, jitter, adaptive speed, pointer rebase, clamp, pinch and endpoint PASS");
    }
}
