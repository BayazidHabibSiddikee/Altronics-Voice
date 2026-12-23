#include <Arduino.h>
#include <Wire.h>
#include "face_state.h"
#include "face_pixels.h"
#ifdef ALTRONICS_SENSOR_DRYRUN
#include "imu6050.h"
#endif
#ifdef ALTRONICS_LAN
#include "lan_bridge.h"
#endif

// Deliberately no defaults for unknown SuperMini clone wiring.
#ifndef OLED_SDA
#define OLED_SDA -1
#endif
#ifndef OLED_SCL
#define OLED_SCL -1
#endif
using namespace altronics;
FaceState state;
FacePixels pixels;
uint8_t lastSent[1024]{};
bool frameValid=false;
uint8_t address=0;
#ifdef ALTRONICS_LAN
LanBridge lan;
char input[112]{};
#else
char input[64]{};
#endif
size_t used=0;
bool overflowed=false;
uint32_t lastFrame=0;
#ifdef ALTRONICS_SENSOR_DRYRUN
bool busReady=false;
Imu6050 imu;
MotionDryRun dryRun;
uint32_t lastSample=0,lastReport=0,lastVirtual=0;
bool wasActive=false;
#endif
bool writeI2c(uint8_t control,const uint8_t* data,size_t count) {
    Wire.beginTransmission(address);
    bool queued = Wire.write(control)==1;
    queued = (Wire.write(data,count)==count) && queued;
    return Wire.endTransmission()==0 && queued;
}
bool probe(uint8_t a) {
    Wire.beginTransmission(a); return Wire.endTransmission()==0;
}
void initPanel(){
    address=0;
    frameValid=false;
    if(OLED_SDA<0 || OLED_SCL<0 || OLED_SDA==OLED_SCL) {
        Serial.println("OLED disabled: configure verified SDA/SCL pins");
        return;
    }
    if(!Wire.begin(OLED_SDA,OLED_SCL,100000)){Serial.println("OLED I2C init failed");return;}
    Wire.setTimeOut(20);
#ifdef ALTRONICS_SENSOR_DRYRUN
    busReady=true;
#endif
    bool a=probe(0x3C),b=probe(0x3D);
    if(a==b){Serial.println(a?"OLED ambiguous: both addresses ACK":"OLED not detected at 0x3C or 0x3D");return;}
    address=a?0x3C:0x3D;
    const uint8_t init[]={0xAE,0xD5,0x80,0xA8,0x3F,0xD3,0x00,0x40,0x8D,0x14,0x20,0x00,0xA1,0xC8,0xDA,0x12,0x81,0x7F,0xD9,0xF1,0xDB,0x40,0xA4,0xA6,0x2E,0xAF};
    if(!writeI2c(0,init,sizeof(init))) {address=0;Serial.println("OLED init transfer failed");return;}
    Serial.printf("SSD1306 address 0x%02X ACK (not a visual verification)\n",address);
}
void draw(uint32_t now) {
    if(!address)return;
    pixels.render(state.tick(now),now);
    if(frameValid && memcmp(lastSent,pixels.data,sizeof(lastSent))==0)return;
    const uint8_t range[]={0x21,0,127,0x22,0,7};
    bool ok=writeI2c(0,range,sizeof(range));
    for(size_t i=0;ok && i<sizeof(pixels.data);i+=16)ok=writeI2c(0x40,pixels.data+i,16);
    if(!ok){address=0;frameValid=false;Serial.println("OLED transfer error; stopped");}
    else {memcpy(lastSent,pixels.data,sizeof(lastSent));frameValid=true;}
}
void setup(){
    Serial.begin(115200);
    Serial.println("Altronics C3 display-only bench; no motion/network/audio");
    initPanel();
#ifdef ALTRONICS_SENSOR_DRYRUN
    if(busReady && imu.begin(millis())) Serial.printf("MPU6050 at 0x%02X; raw telemetry only\n",imu.address());
    else Serial.println("MPU6050 missing, mismatched or ambiguous; virtual moves disabled");
    Serial.println("Joints are simulated; no servo GPIO/PWM initialized");
#endif
}
void loop(){
    uint32_t now=millis();
    state.tick(now);
#ifdef ALTRONICS_SENSOR_DRYRUN
    if(uint32_t(now-lastSample)>=100){
        lastSample=now;
        ImuSample value;
        bool ok=imu.sample(now,value);
        dryRun.sensor(ok,now);
        if(uint32_t(now-lastReport)>=1000){
            lastReport=now;
            if(ok) Serial.printf("imu raw a=%d,%d,%d g=%d,%d,%d\n",value.ax,value.ay,value.az,value.gx,value.gy,value.gz);
            else Serial.println("imu unavailable; simulation stopped");
        }
    }
    VirtualJoints joints=dryRun.tick(now);
    if((dryRun.active() && uint32_t(now-lastVirtual)>=100) || (!dryRun.active() && wasActive)){
        lastVirtual=now;
        Serial.printf("virtual only leg=%d,%d arm=%d,%d\n",joints.leftLeg,joints.rightLeg,joints.leftArm,joints.rightArm);
    }
    wasActive=dryRun.active();
#endif
#ifdef ALTRONICS_LAN
    lan.tick(now,state,address!=0);
#endif
    for (int budget=0;budget<64 && Serial.available();budget++) {
        int c=Serial.read();
        if(c=='\n'){
            input[used]=0;
            Pose p;uint32_t duration;
            if(!overflowed && parseCommand(input,p,duration) && state.set(p,duration,now))
                Serial.printf("accepted %s %lu ms; OLED 0x%02X (not render ACK)\n",name(p),(unsigned long)duration,address);
#ifdef ALTRONICS_LAN
            else if(!overflowed && lan.command(input,now)) {}
#endif
#ifdef ALTRONICS_SENSOR_DRYRUN
            else {
                Demo demo;
                if(!overflowed && parseDemo(input,demo) && dryRun.start(demo,now))
                    Serial.println("virtual demo accepted; no PWM");
                else Serial.println("rejected");
            }
#else
            else Serial.println("rejected");
#endif
            memset(input,0,sizeof(input));used=0;overflowed=false;
        } else if(c!='\r') {
            if(c<32 || c>126 || used>=sizeof(input)-1)overflowed=true;
            else if(!overflowed)input[used++]=char(c);
        }
    }
    if(uint32_t(now-lastFrame)>=125u){lastFrame=now;draw(now);}
    delay(2);
}
