package cz.mysync.app;
final class HistoryRules {
    static final long UNDO_MS=2000;
    static boolean horizontal(float dx,float dy,float slop){return dx < -slop && -dx>Math.abs(dy)*1.5f;}
    static boolean deleteSwipe(float dx,float dy,float width,float slop){return horizontal(dx,dy,slop)&&-dx>=Math.max(slop*3,width*0.25f);}
    static float revealWidth(float dx,float width){return Math.max(0,Math.min(width/2f,-dx));}
    static boolean canUndo(long now,long deadline){return now<deadline;}
}
