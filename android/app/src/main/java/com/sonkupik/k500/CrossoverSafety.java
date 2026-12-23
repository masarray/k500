package com.sonkupik.k500;

/** Equal-gain electrical phase model ONLY; not acoustic safety certification.
 * Independent HP/LP bands are not a phase-correct four-way crossover tree. */
final class CrossoverSafety {
    private final int[][] cached = new int[4][4];
    private boolean initialized;
    private Report last;
    static final class Report {
        final boolean matched,lr24;
        final double peakDb,dipDb;
        final int peakHz,dipHz;
        Report(boolean matched,boolean lr24,double peak,double dip,int peakHz,int dipHz){
            this.matched=matched;this.lr24=lr24;this.peakDb=peak;this.dipDb=dip;this.peakHz=peakHz;this.dipHz=dipHz;
        }
        boolean notable(){return !matched||!lr24||peakDb>0.5||dipDb< -0.5;}
        String message(){
            if(!matched)return "CROSSOVER EDGES MISMATCH · CHECK HP / LP";
            if(!lr24)return "FILTER TYPE NOT LR24 · PHASE UNVERIFIED";
            return String.format(java.util.Locale.US,"IDEAL SUM: %+.1f / %+.1f dB · NOT CALIBRATED",peakDb,dipDb);
        }
    }
    Report analyze(byte[] memory){
        boolean changed=!initialized;
        for(int z=0;z<4;z++){
            int hp=State.file16(memory,OutputProfile.cutoffField(z,true));
            int lp=State.file16(memory,OutputProfile.cutoffField(z,false));
            int ht=Protocol.u(memory[OutputProfile.typeOffset(z,true)]);
            int lt=Protocol.u(memory[OutputProfile.typeOffset(z,false)]);
            int[] v={hp,lp,ht,lt};
            for(int i=0;i<4;i++)if(!initialized||cached[z][i]!=v[i]){cached[z][i]=v[i];changed=true;}
        }
        if(!changed)return last;
        initialized=true;
        boolean matched=true,lr24=true;
        for(int z=0;z<4;z++){
            if(cached[z][0]>=cached[z][1]||cached[z][2]!=7||cached[z][3]!=7)lr24=false;
            if(z<3&&cached[z][0]!=cached[z+1][1])matched=false;
        }
        // Exclude deliberate outer HP/LP speaker-protection roll-offs from the
        // summation flatness window. Equal normalized gain, zero speaker delay.
        double minF=Math.max(20,cached[3][0]*2.0);
        double maxF=Math.min(20000,cached[0][1]/1.5);
        double peak=-999,dip=999;int peakHz=0,dipHz=0;
        if(lr24&&minF<maxF){
            for(int i=0;i<=240;i++){
                double freq=minF*Math.pow(maxF/minF,i/240.0);
                double sr=0,si=0;
                for(int z=0;z<4;z++){
                    double[] hp=lr24(freq,cached[z][0],true),lp=lr24(freq,cached[z][1],false);
                    sr+=hp[0]*lp[0]-hp[1]*lp[1];
                    si+=hp[0]*lp[1]+hp[1]*lp[0];
                }
                double db=20*Math.log10(Math.max(1e-12,Math.hypot(sr,si)));
                if(db>peak){peak=db;peakHz=(int)Math.round(freq);}
                if(db<dip){dip=db;dipHz=(int)Math.round(freq);}
            }
        }else{peak=Double.NaN;dip=Double.NaN;}
        return last=new Report(matched,lr24,peak,dip,peakHz,dipHz);
    }
    /** Analog LR24 complex model: two cascaded Butterworth 2nd-order stages.
     * Actual K500 DSP transfer, driver phases and acoustics are unmeasured. */
    private static double[] lr24(double f,double cut,boolean hp){
        double w=f/Math.max(1,cut),dRe=1-w*w,dIm=Math.sqrt(2)*w;
        double sr=dRe*dRe-dIm*dIm,si=2*dRe*dIm;
        double scale=hp?w*w*w*w:1.0,div=sr*sr+si*si;
        return new double[]{scale*sr/div,-scale*si/div};
    }
}
