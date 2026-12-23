#include "stubs/Wire.h"
#include "../src/imu6050.h"
#include <cassert>
#include <iostream>
WireMock Wire;
using namespace altronics;
int main(){
    Imu6050 imu;
    ImuSample s;
    assert(!imu.begin(0) && !imu.sample(100,s));
    Wire.ack68=true;Wire.who68=0x70;assert(!imu.begin(0));
    Wire.who68=0x68;Wire.ack69=true;assert(!imu.begin(0));
    Wire.ack68=false;Wire.failConfig=true;assert(!imu.begin(10)&&imu.address()==0);
    Wire.failConfig=false;assert(imu.begin(10)&&imu.address()==0x69);
    assert(Wire.configWrites.size()==5);
    assert(Wire.configWrites[0][0]==0x6B&&Wire.configWrites[0][1]==1);
    assert(!imu.sample(109,s)&&imu.sample(110,s)&&s.az==16384);
    Wire.shortRead=true;assert(!imu.sample(120,s)&&!Wire.available());
    Wire.shortRead=false;Wire.raw.fill(0);assert(!imu.sample(130,s));
    Wire.ack69=false;assert(!imu.sample(140,s));
    Wire.ack68=true;Wire.raw[4]=0x40;assert(imu.begin(150)&&imu.address()==0x68);
    assert(imu.sample(250,s)&&s.az==16384);
    std::cout<<"PASS: MPU6050 register I/O, identity, both addresses, ambiguous, warmup, short read and disconnect\n";
}
