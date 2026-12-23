#include "../src/motion_dryrun.h"
#include <cassert>
#include <iostream>
using namespace altronics;
int main(){
    MotionDryRun m;
    assert(!m.start(Demo::Wave,0));
    m.sensor(true,100);
    assert(m.start(Demo::Wave,100));
    assert(m.tick(200).rightArm==50);
    assert(m.tick(451).rightArm==0 && !m.active()); // stale
    m.sensor(true,500);assert(!m.active()); // no auto-resume
    assert(m.start(Demo::Happy,500));
    m.sensor(true,800);auto j=m.tick(800);assert(j.leftArm==-150&&j.rightArm==150&&j.leftLeg==0);
    m.sensor(false,801);assert(m.tick(801).rightArm==0&&!m.active());
    m.sensor(true,900);assert(m.start(Demo::LegCheck,900));
    m.sensor(true,1200);j=m.tick(1200);assert(j.leftLeg==150&&j.rightLeg==-150&&j.leftArm==0);
    assert(m.start(Demo::Stop,1201));assert(m.tick(1201).leftLeg==0&&!m.active());
    m.sensor(true,0xfffffff0u);assert(m.start(Demo::Wave,0xfffffff0u));
    m.sensor(true,0x100u);assert(m.tick(0x100u).rightArm==136);
    m.sensor(true,0x4a0u);assert(!m.tick(0x4a0u).rightArm&&!m.active());
    Demo d;assert(parseDemo("simulate wave",d)&&d==Demo::Wave);
    assert(!parseDemo("servo 90",d)&&!parseDemo("simulate 1000",d)&&!parseDemo("simulate wave extra",d));
    uint8_t raw[14]={0x80,0x00,0x7f,0xff,0x40,0,0,0,0xff,0xff,0,1,0,0};
    ImuSample sample;assert(decodeImu(raw,14,sample));
    assert(sample.ax==-32768&&sample.ay==32767&&sample.az==16384&&sample.gx==-1&&sample.gy==1);
    assert(!decodeImu(raw,13,sample));uint8_t zeros[14]{};assert(!decodeImu(zeros,14,sample));
    std::cout<<"PASS: raw IMU decoding; virtual four-channel gestures; stale, stop, drop, wrap and no auto-resume\n";
}
