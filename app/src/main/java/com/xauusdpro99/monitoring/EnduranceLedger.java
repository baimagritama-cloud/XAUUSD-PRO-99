package com.xauusdpro99.monitoring;

/** Fixed-size, restorable diagnostic counters; never used to authorize forecasts or trading. */
final class EnduranceLedger {
    static final long WINDOW_MS=86_400_000L, MAX_HEARTBEAT_GAP_MS=90_000L;
    static final int IDLE=0, RUNNING=1, ELAPSED=2, STOPPED=3, INTERRUPTED=4;
    static final int LANES=5;
    private static final int FORMAT=1;
    int status=IDLE;
    long start, startWall, finish, boot=-1, process, lastHeartbeat=-1, service=-1;
    long covered, heartbeats, interruptions, gaps, liveSamples;
    int batteryFirst=-1,batteryLast=-1;
    long batterySamples, chargingSamples, pssMaxKb, heapMaxKb, ramSamples, trimEvents, lastTrim=-1;
    long faults, memoryFaults, lowMemorySamples, crashCount, anrCount, otherExitCount,lastExit=-1;
    final long[] analysisCount=new long[2],analysisMaxMs=new long[2],slow=new long[2];
    final long[] voiceCount=new long[LANES],voiceMaxMs=new long[LANES],voiceMissing=new long[LANES];

    static EnduranceLedger begin(long now,long wall,long boot,long process){
        EnduranceLedger x=new EnduranceLedger();
        x.status=RUNNING;x.start=now;x.startWall=wall;x.boot=boot;x.process=process;return x;
    }
    long elapsed(long now){return status==IDLE?0:Math.max(0,Math.min(WINDOW_MS,(status==RUNNING?now:finish)-start));}
    boolean active(long now,long bootNow,long processNow){
        if(status!=RUNNING)return false;
        // If boot count is unavailable, a process restart cannot prove uninterrupted monotonic time.
        if(now<start||now<lastHeartbeat||(boot>=0&&bootNow>=0&&bootNow!=boot)
                ||((boot<0||bootNow<0)&&processNow!=process)){
            status=INTERRUPTED;finish=Math.max(start,lastHeartbeat);lastHeartbeat=-1;return false;
        }
        if(now>=start+WINDOW_MS){status=ELAPSED;finish=start+WINDOW_MS;lastHeartbeat=-1;return false;}
        return true;
    }
    void heartbeat(long now,long bootNow,long processNow,long instance,boolean live,int battery,boolean charging,
            long pssKb,long heapKb,boolean lowMemory){
        // Credit final observed interval only if same service and it straddles the deadline by <=90s.
        if(status==RUNNING && now>=start+WINDOW_MS && now>=lastHeartbeat
                && boot>=0&&bootNow==boot && instance==service&&processNow==process
                && lastHeartbeat>=start&&now-lastHeartbeat<=MAX_HEARTBEAT_GAP_MS)
            covered+=Math.max(0,start+WINDOW_MS-lastHeartbeat);
        if(!active(now,bootNow,processNow))return;
        if(lastHeartbeat>=start&&instance==service&&processNow==process&&now-lastHeartbeat<=MAX_HEARTBEAT_GAP_MS)
            covered+=now-lastHeartbeat;
        else if(service>=0){
            if(instance!=service||processNow!=process)interruptions++;
            else if(lastHeartbeat>=start)gaps++;
        }
        service=instance;process=processNow;lastHeartbeat=now;heartbeats++;
        if(live)liveSamples++;
        if(battery>=0&&battery<=100){
            if(batteryFirst<0)batteryFirst=battery;
            batteryLast=battery;batterySamples++;if(charging)chargingSamples++;
        }
        if(pssKb>=0&&heapKb>=0){ramSamples++;pssMaxKb=Math.max(pssMaxKb,pssKb);heapMaxKb=Math.max(heapMaxKb,heapKb);}
        if(lowMemory)lowMemorySamples++;
    }
    void serviceStopped(long now,long bootNow,long processNow,long instance){
        if(active(now,bootNow,processNow)&&service==instance){
            // Do not infer uptime up to onDestroy; require sampled endpoints.
            lastHeartbeat=-1;service=-1;interruptions++;
        }
    }
    void stop(long now,long bootNow,long processNow){
        if(active(now,bootNow,processNow)){status=STOPPED;finish=now;lastHeartbeat=-1;}
    }
    void analysis(int lane,long startedMs,long elapsedNs,long now){
        if(status!=RUNNING||lane<0||lane>1||startedMs<start||now>=start+WINDOW_MS||elapsedNs<0)return;
        long ms=elapsedNs/1_000_000L;analysisCount[lane]++;analysisMaxMs[lane]=Math.max(analysisMaxMs[lane],ms);
        if(elapsedNs>500_000_000L)slow[lane]++;
    }
    void trim(int level){if(status==RUNNING){trimEvents++;lastTrim=level;}}
    void fault(boolean memory){if(status==RUNNING){faults++;if(memory)memoryFaults++;}}
    void voice(int lane,long requestMs,long now,long latencyNs){
        if(status!=RUNNING||lane<0||lane>=LANES||requestMs<start||now>=start+WINDOW_MS)return;
        if(latencyNs<0){voiceMissing[lane]++;return;}
        voiceCount[lane]++;voiceMaxMs[lane]=Math.max(voiceMaxMs[lane],latencyNs/1_000_000L);
    }
    void osExit(long timestamp,int type){
        if(status!=RUNNING||timestamp<startWall||timestamp<=lastExit)return;
        lastExit=timestamp;
        if(type==1)crashCount++;else if(type==2)anrCount++;else otherExitCount++;
    }
    String encode(){
        StringBuilder s=new StringBuilder();
        long[] a={FORMAT,status,start,startWall,finish,boot,process,lastHeartbeat,service,covered,heartbeats,interruptions,gaps,liveSamples,
                batteryFirst,batteryLast,batterySamples,chargingSamples,pssMaxKb,heapMaxKb,ramSamples,trimEvents,lastTrim,
                faults,memoryFaults,lowMemorySamples,crashCount,anrCount,otherExitCount,lastExit};
        for(long n:a)s.append(n).append(',');
        for(long[] ar:new long[][]{analysisCount,analysisMaxMs,slow,voiceCount,voiceMaxMs,voiceMissing})
            for(long n:ar)s.append(n).append(',');
        return s.toString();
    }
    static EnduranceLedger decode(String encoded){
        if(encoded==null||encoded.isEmpty())return new EnduranceLedger();
        try{
            String[] p=encoded.split(",");
            if(p.length!=51||Integer.parseInt(p[0])!=FORMAT)return new EnduranceLedger();
            long[] a=new long[p.length];for(int i=0;i<p.length;i++)a[i]=Long.parseLong(p[i]);
            EnduranceLedger x=new EnduranceLedger();x.status=(int)a[1];
            if(x.status<IDLE||x.status>INTERRUPTED||a[2]<0||a[9]<0)return new EnduranceLedger();
            x.start=a[2];x.startWall=a[3];x.finish=a[4];x.boot=a[5];x.process=a[6];x.lastHeartbeat=a[7];x.service=a[8];
            x.covered=a[9];x.heartbeats=a[10];x.interruptions=a[11];x.gaps=a[12];x.liveSamples=a[13];
            x.batteryFirst=(int)a[14];x.batteryLast=(int)a[15];x.batterySamples=a[16];x.chargingSamples=a[17];
            x.pssMaxKb=a[18];x.heapMaxKb=a[19];x.ramSamples=a[20];x.trimEvents=a[21];x.lastTrim=a[22];
            x.faults=a[23];x.memoryFaults=a[24];x.lowMemorySamples=a[25];x.crashCount=a[26];x.anrCount=a[27];x.otherExitCount=a[28];x.lastExit=a[29];
            int k=30;for(long[] ar:new long[][]{x.analysisCount,x.analysisMaxMs,x.slow,x.voiceCount,x.voiceMaxMs,x.voiceMissing})
                for(int i=0;i<ar.length;i++)ar[i]=a[k++];
            return x;
        }catch(RuntimeException e){return new EnduranceLedger();}
    }
}
