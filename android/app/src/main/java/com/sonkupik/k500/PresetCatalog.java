package com.sonkupik.k500;

import java.util.Arrays;
import java.util.Locale;

/** Android catalog presentation only. Original asset names remain canonical. */
final class PresetCatalog {
    static final int BANKS=5, BANK_SIZE=10, SIZE=BANKS*BANK_SIZE;
    static final String[] TITLES={"FOCUS A · BT R6","GEN5 · D2R USB AUDIO","GEN3 · BT","GEN3 · USB AUDIO","LEGACY SONKUPIK"};

    private PresetCatalog(){}
    static int canonicalNumber(String f){
        if(f==null||!f.endsWith(".k500")||f.length()<8||f.charAt(2)!='_')return 0;
        try{return Integer.parseInt(f.substring(0,2));}catch(NumberFormatException e){return 0;}
    }
    static int displayNumber(String f){
        int n=canonicalNumber(f);
        return n>=1&&n<=40?n:n>=42&&n<=51?n-1:0;
    }
    static String[] ordered(String[] assets){
        String[] files=new String[SIZE];
        if(assets==null)throw new IllegalStateException("Missing Android preset library");
        for(String f:assets){
            int n=displayNumber(f);if(n==0)continue;
            if(files[n-1]!=null)throw new IllegalStateException("Duplicate preset "+n);
            files[n-1]=f;
        }
        if(Arrays.asList(files).contains(null))throw new IllegalStateException("Android preset library incomplete");
        return files;
    }
    static int bank(String f){int n=displayNumber(f);return n==0?-1:(n-1)/BANK_SIZE;}
    static boolean usb(String f){int b=bank(f);return b==1||b==3;}
    static String labelNumber(String f){return String.format(Locale.ROOT,"%02d",displayNumber(f));}
    static String name(String f){
        String n=f.substring(3,f.length()-5);
        switch(bank(f)){
            case 0:n=n.replaceFirst("^FOCUS_","").replaceFirst("_BT$","");break;
            case 1:n=n.replaceFirst("_D2R$","");break;
            case 2:case 3:n=n.replaceFirst("_UAUDIO$","").replaceFirst("_GEN3_ARI$","").replaceFirst("_GEN3$","");break;
        }
        return n.replace('_',' ');
    }
    static String displayLabel(String f){return displayNumber(f)==0?f:labelNumber(f)+" "+name(f);}
}
