#pragma once
#include "face_state.h"
#include <stdint.h>
#include <string.h>
namespace altronics {
class FacePixels {
public:
    uint8_t data[1024]{};
    void pixel(int x, int y) {
        if (x>=0 && x<128 && y>=0 && y<64) data[(y/8)*128+x] |= 1u << (y%8);
    }
    void box(int x,int y,int w,int h){ for(int i=x;i<x+w;i++) for(int j=y;j<y+h;j++) pixel(i,j); }
    void roundEye(int x,int y) {
        box(x+5,y,22,34); box(x,y+5,32,24);
        box(x+2,y+2,28,30);
    }
    void render(Pose p, uint32_t now) {
        memset(data,0,sizeof(data));
        bool blink = (now%3200u)>=3060u;
        for(int x: {20,76}) {
            if(blink) { box(x,31,32,4); continue; }
            switch(p) {
               case Pose::Happy:
                   for(int i=0;i<32;i++){int d=i-15;box(x+i,33-(225-d*d)/20,1,5);} break;
               case Pose::Sad:
                   for(int i=0;i<32;i++){int d=(x==20)?i:31-i;box(x+i,22+d/3,1,6);} break;
               case Pose::Thinking:
                   roundEye(x+(x==20?0:2),14); break;
               default: roundEye(x,14); break;
            }
        }
        if(p==Pose::Thinking) {
            int phase=(now/300u)%3u;
            for(int i=0;i<=phase;i++) box(55+7*i,54,3,3);
        }
    }
};
}
