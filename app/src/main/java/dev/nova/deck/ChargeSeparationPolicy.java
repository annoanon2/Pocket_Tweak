package dev.nova.deck;

/** Hysteresis for charging separation: pause at or above "stop at", charge again at or below "resume at". */
final class ChargeSeparationPolicy {
    enum Action { SEPARATE, RESTORE, KEEP }
    static final int MIN_STOP = 50, MAX_STOP = 100, MIN_GAP = 5, MIN_RESUME = 5;
    private ChargeSeparationPolicy(){}

    static int clampStop(int stop){return Math.max(MIN_STOP,Math.min(MAX_STOP,stop));}
    static int clampResume(int resume,int stop){return Math.max(MIN_RESUME,Math.min(resume,clampStop(stop)-MIN_GAP));}

    static Action decide(boolean enabled,int level,int stop,int resume,boolean separated){
        if(!enabled)return separated?Action.RESTORE:Action.KEEP;
        if(level<0||level>100)return separated?Action.RESTORE:Action.KEEP;
        int cleanStop=clampStop(stop),cleanResume=clampResume(resume,cleanStop);
        if(!separated&&level>=cleanStop)return Action.SEPARATE;
        if(separated&&level<=cleanResume)return Action.RESTORE;
        return Action.KEEP;
    }
}
