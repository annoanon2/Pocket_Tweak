package dev.nova.deck;

/**
 * Charging separation, decided from the battery level alone:
 * below "stop at" the battery charges up to it, then the charger runs the device directly (HOLD).
 * Above "stop at" the charger is cut off until the battery has come down to exactly that level
 * (DRAIN), then HOLD. In HOLD, charging starts again at "resume at".
 */
final class ChargeSeparationPolicy {
    enum Mode { CHARGE, DRAIN, HOLD }
    static final int MIN_STOP = 50, MAX_STOP = 100, MIN_GAP = 5, MIN_RESUME = 5;
    private ChargeSeparationPolicy(){}

    static int clampStop(int stop){return Math.max(MIN_STOP,Math.min(MAX_STOP,stop));}
    static int clampResume(int resume,int stop){return Math.max(MIN_RESUME,Math.min(resume,clampStop(stop)-MIN_GAP));}

    /** @param holding charging is paused right now and should wait for "resume at" (never with Top up); @param canDrain the firmware can cut the charger off */
    static Mode next(boolean enabled,int level,int stop,int resume,boolean holding,boolean canDrain){
        if(!enabled||level<0||level>100)return Mode.CHARGE;
        int cleanStop=clampStop(stop),cleanResume=clampResume(resume,cleanStop);
        if(level>cleanStop)return canDrain?Mode.DRAIN:Mode.HOLD;
        if(level==cleanStop)return Mode.HOLD;
        return holding&&level>cleanResume?Mode.HOLD:Mode.CHARGE;
    }

    /** What the widget and Settings say. */
    static String describe(Mode mode,int level,int stop,boolean connected,boolean canDrain){
        if(!connected)return "Ready: stops at "+stop+"% when plugged in";
        switch(mode){
            case DRAIN:return "Draining to "+stop+"%";
            case HOLD:return level>stop&&!canDrain?"Holding at "+level+"% (this firmware can't drain to "+stop+"%)":"Holding at "+level+"%, running from the charger";
            default:return "Charging to "+stop+"%";
        }
    }

    /**
     * The charger cut-off, run as root through Retroid's service. The loop that switches the
     * charger off is the one that switches it back on, so the cut-off can't outlive it: it ends at
     * the target level, when the charger is unplugged, when Pocket_Tweak stops running, when
     * anything else switches the charger on, or after 12 hours. A newer cut-off takes over by
     * writing its own token.
     */
    static String drainCommand(String battery,String usb,String tokenFile,String token,int target,String aliveCheck,int seconds){
        return "setsid sh -c 'echo "+token+" > "+tokenFile+"; [ \"$(cat "+tokenFile+")\" = "+token+" ] || exit; "
            +"echo 1 > "+battery+"input_suspend; n=0; while [ $n -lt "+(43200/Math.max(1,seconds))+" ]; do sleep "+seconds+"; "
            +"[ \"$(cat "+tokenFile+")\" = "+token+" ] || break; "
            +"[ \"$(cat "+battery+"input_suspend)\" = 1 ] || break; "
            +"[ \"$(cat "+battery+"capacity)\" -gt "+target+" ] || break; "
            +"case \"$(cat "+usb+"typec_mode)\" in Nothing*|\"\") break;; esac; "
            +aliveCheck+" >/dev/null || break; n=$((n+1)); done; "
            +"c=$(cat "+tokenFile+"); if [ -z \"$c\" ] || [ \"$c\" = "+token+" ]; then echo 0 > "+battery+"input_suspend; rm -f "+tokenFile+"; fi' >/dev/null 2>&1 &";
    }
}
