#pragma once
#include <cstddef>
#include <cstdint>
#include <vector>
struct WireMock {
    bool started=false, ack3c=false,ack3d=false,failData=false;
    uint8_t addr=0;
    int sent=0;
    std::vector<uint8_t> pending;
    bool begin(int,int,unsigned long){started=true;return true;}
    void setTimeOut(unsigned){}
    void beginTransmission(uint8_t a){addr=a;pending.clear();}
    size_t write(uint8_t b){pending.push_back(b);return 1;}
    size_t write(const uint8_t* data,size_t n){pending.insert(pending.end(),data,data+n);return n;}
    uint8_t endTransmission(){if(!(addr==0x3C?ack3c:ack3d))return 2;if(!pending.empty()){if(failData)return 3;sent++;}return 0;}
};
extern WireMock Wire;
