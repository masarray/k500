package com.sonkupik.k500;

/** Map the Figma rails and flexible content to the whole landscape viewport.
 * The exact inverse is used for all pointer hit testing and drag gestures. */
final class Viewport {
    static final float W=932,H=430, TOP=52,BOTTOM=405;
    final float sx,rail,body,unit,footer,headEnd,bodyEnd,height;
    Viewport(float width,float height){
        this.height=Math.max(1,height);
        sx=Math.max(1,width)/W;
        unit=Math.min(sx,this.height/(BOTTOM+4));
        rail=unit;
        headEnd=TOP*rail;
        footer=4*unit/(H-BOTTOM);
        bodyEnd=this.height-4*unit;
        body=(bodyEnd-headEnd)/(BOTTOM-TOP);
    }
    float y(float design){return design<=TOP?design*rail:design>=BOTTOM?bodyEnd+(design-BOTTOM)*footer:headEnd+(design-TOP)*body;}
    float inverseY(float pixel){return pixel<=headEnd?pixel/rail:pixel>=bodyEnd?BOTTOM+(pixel-bodyEnd)/footer:TOP+(pixel-headEnd)/body;}
    float inverseX(float pixel){return pixel/sx;}
}
