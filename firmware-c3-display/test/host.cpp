#include "../src/face_state.h"
#include "../src/face_pixels.h"
#include <cassert>
#include <cstring>
#include <iostream>
using namespace altronics;
int main(){
    FaceState f;
    assert(f.tick(0)==Pose::Neutral);
    f.set(Pose::Happy,2000,0);
    assert(f.tick(1999)==Pose::Happy && f.tick(2000)==Pose::Neutral);
    f.set(Pose::Happy,2000,0);f.set(Pose::Happy,2000,1000);
    assert(f.tick(2000)==Pose::Happy && f.tick(2999)==Pose::Happy && f.tick(3000)==Pose::Neutral);
    f.set(Pose::Happy,2000,4000);f.set(Pose::Sad,2000,5000);
    assert(f.tick(6999)==Pose::Sad && f.tick(7000)==Pose::Neutral);
    f.set(Pose::Thinking,0,8000);f.set(Pose::Happy,2000,8100);
    assert(f.tick(10100)==Pose::Thinking);
    f.set(Pose::Happy,2000,11000);f.set(Pose::Happy,0,11010);
    assert(f.tick(14000)==Pose::Happy);
    f.reset();f.set(Pose::Sad,20,UINT32_MAX-5);
    assert(f.tick(UINT32_MAX)==Pose::Sad && f.tick(13)==Pose::Sad && f.tick(14)==Pose::Neutral);
    assert(!f.set(Pose::Happy,10001,14) && f.tick(14)==Pose::Neutral);
    Pose p;uint32_t duration;
    assert(parseCommand("face happy 2000",p,duration) && p==Pose::Happy && duration==2000);
    assert(parseCommand("face neutral 0",p,duration) && p==Pose::Neutral && duration==0);
    for(const char* s:{"motor 90","face angry 100","face happy -1","face happy 10001","face happy 9999999999999","face happy 1 extra","face happy","face happy ","face  happy 1","face happy 1.2","face happy  1","face happy 1\r","face happy 0xFF"}) assert(!parseCommand(s,p,duration));
    FacePixels a,b,c,d; a.render(Pose::Neutral,0);b.render(Pose::Happy,0);c.render(Pose::Sad,0);d.render(Pose::Thinking,0);
    assert(memcmp(a.data,b.data,1024)&&memcmp(b.data,c.data,1024)&&memcmp(c.data,d.data,1024)&&memcmp(a.data,d.data,1024));
    FacePixels blink; blink.render(Pose::Neutral,3100);assert(memcmp(a.data,blink.data,1024));
    std::cout << "PASS: six timer scenarios, bounds, strict parser, four distinct face buffers and blink\n";
}
