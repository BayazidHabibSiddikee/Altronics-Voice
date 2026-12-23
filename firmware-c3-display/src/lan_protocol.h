#pragma once
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>
#include "face_state.h"
namespace altronics {
inline void hexEncode(const uint8_t* in,size_t n,char* out){
    static const char* h="0123456789abcdef";
    for(size_t i=0;i<n;i++){out[i*2]=h[in[i]>>4];out[i*2+1]=h[in[i]&15];}out[2*n]=0;
}
inline int nibble(char c){if(c>='0'&&c<='9')return c-'0';if(c>='a'&&c<='f')return c-'a'+10;return -1;}
inline bool isHex(const char* s,size_t n){if(strlen(s)!=n)return false;for(size_t i=0;i<n;i++)if(nibble(s[i])<0)return false;return true;}
inline bool eqMac(const char* a,const char* b){
    if(!isHex(a,64)||!isHex(b,64))return false;
    unsigned diff=0;for(size_t i=0;i<64;i++)diff|=unsigned(uint8_t(a[i])^uint8_t(b[i]));return diff==0;
}
using Signer=bool(*)(const uint8_t*,const char*,char*);
inline bool requestMac(const uint8_t* key,const char* nonce,Pose pose,Signer signer,char* out){
    if(!isHex(nonce,32))return false;
    char message[80];snprintf(message,sizeof(message),"c3-face-v1|%s|%s",nonce,name(pose));
    return signer(key,message,out);
}
inline bool replyMac(const uint8_t* key,const char* nonce,Pose pose,bool panel,Signer signer,char* out){
    if(!isHex(nonce,32))return false;
    char message[96];snprintf(message,sizeof(message),"c3-ack-v1|%s|%s|%s",nonce,name(pose),panel?"panel-ready":"panel-missing");
    return signer(key,message,out);
}
inline bool authenticate(const char* line,const uint8_t* key,const char* nonce,Signer signer,Pose& pose){
    if(strncmp(line,"C3/1 FACE ",10))return false;
    const char* p=line+10;const char* space=strchr(p,' ');
    if(!space||space-p<1||space-p>8)return false;
    char label[9]{};memcpy(label,p,size_t(space-p));Pose candidate;
    if(!parsePose(label,candidate))return false;
    char expected[65]{};
    if(!requestMac(key,nonce,candidate,signer,expected)||!eqMac(space+1,expected))return false;
    pose=candidate;return true;
}
inline bool privateV4(uint8_t a,uint8_t b){
    return a==10||(a==172&&b>=16&&b<=31)||(a==192&&b==168);
}
}
