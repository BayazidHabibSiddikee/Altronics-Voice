#include "stubs/Arduino.h"
#include "stubs/Wire.h"
#include <cassert>
#include <iostream>
#include "../src/main.cpp"
uint32_t fakeNow=0;SerialMock Serial;WireMock Wire;
int main(){
    Wire.ack3c=true;Wire.ack68=true;
    setup();assert(address==0x3C&&imu.address()==0x68);
    assert(Serial.out.find("no servo GPIO/PWM")!=std::string::npos);
    Serial.in="simulate wave\n";loop();assert(!dryRun.active());
    fakeNow=100;Serial.in="simulate wave\n";loop();assert(dryRun.active());
    fakeNow=200;loop();assert(Serial.out.find("virtual only leg=0,0 arm=0,50")!=std::string::npos);
    Serial.in="face happy 2000\n";fakeNow=300;loop();assert(state.tick(fakeNow)==Pose::Happy);
    Wire.ack68=false;fakeNow=400;loop();assert(!dryRun.active());
    assert(Serial.out.find("virtual only leg=0,0 arm=0,0")!=std::string::npos);
    Wire.ack68=true;fakeNow=500;loop();assert(!dryRun.active());
    Serial.in="servo 90\n";loop();assert(!dryRun.active());
    Serial.in="simulate leg-check\n";fakeNow=600;loop();assert(dryRun.active());
    Serial.in="simulate stop\n";fakeNow=700;loop();assert(!dryRun.active());
    std::cout<<"PASS: OLED + IMU + virtual motion firmware entry; sensor dropout stopped simulation\n";
}
