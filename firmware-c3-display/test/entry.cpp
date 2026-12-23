#include "stubs/Arduino.h"
#include "stubs/Wire.h"
#include <cassert>
#include <iostream>
#include "../src/main.cpp"
uint32_t fakeNow=0;
SerialMock Serial;
WireMock Wire;
int main(){
    // GPIO values are mock-only; not wiring recommendations.
    setup();
#ifdef EXPECT_DISABLED
    assert(!Wire.started && address==0);
    assert(Serial.out.find("configure verified")!=std::string::npos);
#else
    assert(Wire.started && address==0);
    assert(Serial.out.find("not detected")!=std::string::npos);
    Wire.ack3c=Wire.ack3d=true;initPanel();
    assert(!address && Serial.out.find("ambiguous")!=std::string::npos);
    Wire.ack3c=false;initPanel();assert(address==0x3D && Wire.sent==1);
    fakeNow=125;loop();assert(Wire.sent==66);
    fakeNow=250; loop(); assert(Wire.sent==66); // identical pixels: no bus transfer
    Wire.failData=true; state.set(Pose::Happy,2000,375); fakeNow=375;loop();
    assert(address==0 && Serial.out.find("transfer error")!=std::string::npos);
    Wire.failData=false;Wire.ack3d=false;Wire.ack3c=true;initPanel();assert(address==0x3C);
#endif
    Serial.in="face happy 2000\n";loop();assert(state.tick(fakeNow)==Pose::Happy);
    auto start=fakeNow;
    fakeNow=start+1000;Serial.in="face happy 2000\n";loop();
    assert(state.tick(start+2001)==Pose::Happy);
    fakeNow=start+1500;Serial.in="face sad 2000\n";loop();assert(state.tick(fakeNow)==Pose::Sad);
    fakeNow=start+3500;loop();assert(state.tick(fakeNow)==Pose::Neutral);
    Serial.in=std::string(70,'x')+"face happy 2000\n";loop();loop();assert(state.tick(fakeNow)==Pose::Neutral);
    assert(Serial.out.find("rejected")!=std::string::npos);
    Serial.in="motor 90\n";loop();assert(state.tick(fakeNow)==Pose::Neutral);
    Serial.in="face thinking 1000\n";loop();assert(state.tick(fakeNow)==Pose::Thinking);
    std::cout<<"PASS: firmware entry with mock Serial/Wire\n";
}
