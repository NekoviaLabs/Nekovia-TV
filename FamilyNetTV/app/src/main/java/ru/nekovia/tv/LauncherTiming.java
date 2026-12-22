package ru.nekovia.tv;

/** Deadlines in elapsed-realtime milliseconds; clock ticks aligned to wall time. */
final class LauncherTiming {
    static final long NEVER=Long.MAX_VALUE;
    static long untilMinute(long wallMillis){return 60_000L-Math.floorMod(wallMillis,60_000L);}
    static long idleNext(long userAt,long now,int hide,int dim,int sleep,boolean ambient,boolean dimmed,boolean sleeping){
        if(!ambient)return userAt+hide*60_000L;
        long next=userAt+((Math.max(0,now-userAt)/120_000L)+1)*120_000L;
        if(!dimmed)next=Math.min(next,userAt+Math.max(hide,dim)*60_000L);
        if(!sleeping)next=Math.min(next,userAt+Math.max(hide,sleep)*60_000L);
        return next;
    }
    static boolean intersects(java.util.Set<String> changed,java.util.Collection<String> dependencies){
        if(changed==null)return true;
        for(String id:dependencies)if(changed.contains(id))return true;
        return false;
    }
    static int sampleSize(int width,int height,int targetWidth,int targetHeight){
        if(width<1||height<1)return 1;
        int tw=Math.max(1,Math.min(3840,targetWidth)),th=Math.max(1,Math.min(2160,targetHeight));
        long budget=Math.min(8_294_400L,2L*tw*th);
        int sample=1;
        while(sample<16384){
            long w=((long)width+sample-1)/sample,h=((long)height+sample-1)/sample;
            if(w<=2L*tw&&h<=2L*th&&w*h<=budget)break;
            sample*=2;
        }
        // If a smaller power-of-two decode already resolves the actual viewport, save memory.
        while(sample<16384&&(long)width/(2*sample)>=tw&&(long)height/(2*sample)>=th)sample*=2;
        return sample;
    }
    private LauncherTiming(){}
}
