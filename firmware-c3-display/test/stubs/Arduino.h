#pragma once
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <string>
extern uint32_t fakeNow;
inline uint32_t millis(){return fakeNow;}
inline void delay(unsigned long n){fakeNow+=n;}
struct SerialMock {
    std::string in, out;
    void begin(unsigned long){}
    int available(){return static_cast<int>(in.size());}
    int read(){auto c=in.front();in.erase(0,1);return c;}
    void println(const char* s){out+=s;out+='\n';}
    template<class ...Args> void printf(const char* fmt, Args... args){char b[256];std::snprintf(b,sizeof(b),fmt,args...);out+=b;}
};
extern SerialMock Serial;
