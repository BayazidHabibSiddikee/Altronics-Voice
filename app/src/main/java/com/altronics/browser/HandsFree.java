package com.altronics.browser;

/** Foreground-only, bounded turn-taking. Not a full duplex audio transport. */
final class HandsFree {
    enum Stage { OFF, LISTENING, WAITING, SPEAKING }
    private Stage stage=Stage.OFF;
    private int turns;
    boolean active(){return stage!=Stage.OFF;}
    Stage stage(){return stage;}
    boolean start(){if(active())return false;turns=0;stage=Stage.LISTENING;return true;}
    void stop(){stage=Stage.OFF;}
    boolean heard(){if(stage!=Stage.LISTENING)return false;stage=Stage.WAITING;turns++;return true;}
    boolean replying(){if(stage!=Stage.WAITING)return false;stage=Stage.SPEAKING;return true;}
    boolean spoken(){if(stage!=Stage.SPEAKING)return false;if(turns>=10){stop();return false;}stage=Stage.LISTENING;return true;}
    boolean interrupt(){if(stage!=Stage.SPEAKING)return false;if(turns>=10){stop();return false;}stage=Stage.LISTENING;return true;}
}
