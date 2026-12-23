#pragma once
#include <Wire.h>
#include <initializer_list>
#include "motion_dryrun.h"
namespace altronics {
class Imu6050 {
    uint8_t address_=0;
    uint32_t began_=0;
    template<size_t N> bool readRegister(uint8_t addr,uint8_t reg,uint8_t (&data)[N]){
        Wire.beginTransmission(addr);
        bool queued=Wire.write(reg)==1;
        if(Wire.endTransmission(false)!=0||!queued)return false;
        if(Wire.requestFrom(addr,uint8_t(N),uint8_t(1))!=N){while(Wire.available())Wire.read();return false;}
        for(size_t i=0;i<N;i++){
            int v=Wire.read();
            if(v<0)return false;
            data[i]=uint8_t(v);
        }
        return true;
    }
    bool writeRegister(uint8_t reg,uint8_t v){
        Wire.beginTransmission(address_);
        bool queued=Wire.write(reg)==1;
        queued=Wire.write(v)==1&&queued;
        return Wire.endTransmission()==0&&queued;
    }
public:
    uint8_t address()const{return address_;}
    bool begin(uint32_t now){
        address_=0;
        uint8_t found=0;
        for(uint8_t a:{uint8_t(0x68),uint8_t(0x69)}){
            uint8_t who[1]{};
            if(readRegister(a,0x75,who)&&who[0]==0x68){
                if(found)return false;  // two matching devices: don't guess
                found=a;
            }
        }
        address_=found;
        if(!address_)return false;
        if(!writeRegister(0x6B,0x01)||!writeRegister(0x1A,0x03)||
           !writeRegister(0x19,0x09)||!writeRegister(0x1B,0)||
           !writeRegister(0x1C,0)){address_=0;return false;}
        began_=now;
        return true;
    }
    bool sample(uint32_t now,ImuSample& out){
        if(!address_||uint32_t(now-began_)<100)return false;
        uint8_t data[14]{};
        return readRegister(address_,0x3B,data)&&decodeImu(data,14,out);
    }
};
}
