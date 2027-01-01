package cz.mysync.app;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Only user preferences and credentials explicitly retained during account replacement. */
final class PrivacyRules {
    private static final Set<String> RETAINED=new HashSet<>(Arrays.asList(
        "garmin","intervals","theme","color","automatic","interval","days","wifi",
        "notify_success","notify_error","intervals_link_target",
        "sport_run","sport_cycle","sport_swim","sport_strength","sport_walk",
        "activity_days","activity_sport","activity_state","activity_from","activity_to"));
    static boolean retainOnAccountChange(String key){return RETAINED.contains(key);}
}
