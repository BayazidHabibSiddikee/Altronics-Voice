#pragma once
#include <stdint.h>
#include <stddef.h>
#include <string.h>
namespace altronics {
// Logical positions, not degrees, pulses, calibrated limits or motor commands.
enum class Demo:uint8_t { Stop, Wave, Happy, LegCheck };
inline bool parseDemo(const char* s,Demo& d){
    if(!strcmp(s,"simulate stop"))d=Demo::Stop;
    else if(!strcmp(s,"simulate wave"))d=Demo::Wave;
    else if(!strcmp(s,"simulate happy"))d=Demo::Happy;
    else if(!strcmp(s,"simulate leg-check"))d=Demo::LegCheck;
    else return false;
    return true;
}
struct VirtualJoints {
    int16_t leftLeg=0,rightLeg=0,leftArm=0,rightArm=0;
};
class MotionDryRun {
    Demo demo_=Demo::Stop;
    bool valid_=false;
    uint32_t sensorAt_=0,started_=0;
public:
    void sensor(bool valid,uint32_t now){
        valid_=valid;
        if(valid) sensorAt_=now;
        else demo_=Demo::Stop;
    }
    bool fresh(uint32_t now) const {return valid_ && uint32_t(now-sensorAt_)<=350;}
    bool start(Demo d,uint32_t now){
        if(d==Demo::Stop){demo_=d;return true;}
        if(!fresh(now)){demo_=Demo::Stop;return false;}
        demo_=d;started_=now;return true;
    }
    bool active()const{return demo_!=Demo::Stop;}
    VirtualJoints tick(uint32_t now){
        VirtualJoints out;
        uint32_t elapsed=now-started_;
        if(!fresh(now)||elapsed>=1200)demo_=Demo::Stop;
        if(demo_==Demo::Stop)return out;
        // Simple triangular, bounded virtual reference positions. No PWM mapping.
        int16_t step=elapsed<600?int16_t(elapsed/2):int16_t((1200-elapsed)/2);
        if(demo_==Demo::Wave)out.rightArm=step;
        else if(demo_==Demo::Happy){out.leftArm=-step;out.rightArm=step;}
        else if(demo_==Demo::LegCheck){out.leftLeg=step;out.rightLeg=-step;}
        return out;
    }
};
struct ImuSample {
    int16_t ax=0,ay=0,az=0,temp=0,gx=0,gy=0,gz=0;
};
inline int16_t decode16(uint8_t hi,uint8_t lo){
    uint16_t u=uint16_t(uint16_t(hi)<<8)|lo;
    return int16_t(u<32768?int32_t(u):int32_t(u)-65536);
}
inline bool decodeImu(const uint8_t* data,size_t size,ImuSample& out){
    if(size!=14)return false;
    out.ax=decode16(data[0],data[1]);out.ay=decode16(data[2],data[3]);out.az=decode16(data[4],data[5]);
    out.temp=decode16(data[6],data[7]);out.gx=decode16(data[8],data[9]);out.gy=decode16(data[10],data[11]);out.gz=decode16(data[12],data[13]);
    // No all-zero sample may serve as a valid readiness signal.
    return out.ax||out.ay||out.az||out.gx||out.gy||out.gz;
}
}
