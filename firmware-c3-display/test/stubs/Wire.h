#pragma once
#include <cstddef>
#include <cstdint>
#include <vector>
#include <array>
struct WireMock {
    bool started=false, ack3c=false,ack3d=false,failData=false;
    bool ack68=false,ack69=false,shortRead=false,failConfig=false;
    uint8_t who68=0x68,who69=0x68,lastRegister=0;
    std::array<uint8_t,14> raw{{0,0,0,0,0x40,0,0,0,0,0,0,0,0,0}};
    std::vector<uint8_t> response;
    std::vector<std::array<uint8_t,2>> configWrites;
    uint8_t addr=0;
    int sent=0;
    std::vector<uint8_t> pending;
    bool begin(int,int,unsigned long){started=true;return true;}
    void setTimeOut(unsigned){}
    void beginTransmission(uint8_t a){addr=a;pending.clear();}
    size_t write(uint8_t b){pending.push_back(b);return 1;}
    size_t write(const uint8_t* data,size_t n){pending.insert(pending.end(),data,data+n);return n;}
    uint8_t endTransmission(bool stop=true){
        if(addr==0x68||addr==0x69){
            if(!(addr==0x68?ack68:ack69))return 2;
            if(pending.size()==1 && !stop){lastRegister=pending[0];return 0;}
            if(pending.size()==2 && stop){
                if(failConfig)return 3;
                configWrites.push_back({{pending[0],pending[1]}});return 0;
            }
            return 3;
        }
        if(!(addr==0x3C?ack3c:ack3d))return 2;
        if(!pending.empty()){if(failData)return 3;sent++;}
        return 0;
    }
    size_t requestFrom(uint8_t a,uint8_t n,bool stop){
        response.clear();
        if(!stop || !(a==0x68?ack68:(a==0x69&&ack69)))return 0;
        if(lastRegister==0x75 && n==1)response.push_back(a==0x68?who68:who69);
        else if(lastRegister==0x3B && n==14)response.assign(raw.begin(),raw.end()-(shortRead?1:0));
        return response.size();
    }
    int available(){return int(response.size());}
    int read(){if(response.empty())return -1;int v=response.front();response.erase(response.begin());return v;}
};
extern WireMock Wire;
