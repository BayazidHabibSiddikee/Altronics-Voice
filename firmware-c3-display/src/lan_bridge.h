#pragma once
#include <WiFi.h>
#include <esp_system.h>
#include <mbedtls/md.h>
#include "lan_protocol.h"

namespace altronics {
inline bool signHmac(const uint8_t* key,const char* message,char* out){
    uint8_t mac[32];
    const auto* info=mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if(!info||mbedtls_md_hmac(info,key,16,reinterpret_cast<const uint8_t*>(message),strlen(message),mac)!=0)return false;
    hexEncode(mac,32,out);return true;
}
class LanBridge {
    WiFiServer server_{8765};
    WiFiClient peer_;
    bool requested_=false,listening_=false,paired_=false;
    uint8_t key_[16]{};
    char nonce_[33]{},line_[100]{};
    size_t used_=0;
    uint32_t pairedAt_=0,connectionAt_=0,joinAt_=0;
    void closePeer(){peer_.stop();used_=0;memset(nonce_,0,sizeof(nonce_));}
    void clearPair(){closePeer();paired_=false;memset(key_,0,sizeof(key_));}
    void stopServer(){clearPair();if(listening_)server_.end();listening_=false;}
    void off(){stopServer();requested_=false;WiFi.disconnect(true,false);WiFi.mode(WIFI_OFF);Serial.println("LAN stopped");}
public:
    bool command(char* input,uint32_t now){
        if(!strcmp(input,"wifi-off")){off();return true;}
        if(!strcmp(input,"pair")){
            if(!listening_){Serial.println("LAN not ready");return true;}
            clearPair();esp_fill_random(key_,sizeof(key_));paired_=true;pairedAt_=now;
            char keyHex[33];hexEncode(key_,16,keyHex);
            Serial.printf("Pair on trusted LAN: %s port 8765 key %s (5 minutes)\n",WiFi.localIP().toString().c_str(),keyHex);
            memset(keyHex,0,sizeof(keyHex));return true;
        }
        if(strncmp(input,"wifi ",5))return false;
        char* ssid=input+5;char* delimiter=strchr(ssid,'|');
        if(!delimiter||delimiter==ssid||delimiter-ssid>32||strlen(delimiter+1)<8||strlen(delimiter+1)>63||strchr(delimiter+1,'|')){
            Serial.println("Rejected Wi-Fi format; use wifi SSID|password on private WPA network");return true;
        }
        *delimiter=0;
        stopServer();WiFi.persistent(false);WiFi.disconnect(false,false);
        WiFi.mode(WIFI_STA);WiFi.setAutoReconnect(false);
        WiFi.begin(ssid,delimiter+1);requested_=true;joinAt_=now;
        Serial.println("Joining local Wi-Fi; credentials not logged");
        return true;
    }
    void tick(uint32_t now,FaceState& face,bool panel){
        if(!requested_)return;
        if(WiFi.status()!=WL_CONNECTED){
            if(listening_){off();face.reset();return;}
            if(uint32_t(now-joinAt_)>=20000){Serial.println("Wi-Fi timed out");off();}
            return;
        }
        auto ip=WiFi.localIP();
        if(!privateV4(ip[0],ip[1])){Serial.println("Private IPv4 required");off();return;}
        if(!listening_){server_.begin();listening_=true;Serial.printf("LAN ready at %s:8765; type pair\n",ip.toString().c_str());}
        if(paired_&&uint32_t(now-pairedAt_)>=300000){clearPair();face.reset();Serial.println("Pair expired");}
        if(peer_ && (!peer_.connected()||uint32_t(now-connectionAt_)>=3000))closePeer();
        if(!peer_){
            WiFiClient incoming=server_.available();
            if(incoming){
                auto remote=incoming.remoteIP();
                if(!paired_ || !privateV4(remote[0],remote[1])){incoming.stop();return;}
                peer_=incoming;peer_.setTimeout(1);connectionAt_=now;used_=0;
                uint8_t n[16];esp_fill_random(n,sizeof(n));hexEncode(n,sizeof(n),nonce_);
                peer_.printf("C3/1 %s\n",nonce_);
            }
        }
        if(!peer_)return;
        for(unsigned budget=0;budget<100 && peer_.available();budget++){
            int c=peer_.read();
            if(c=='\n'){
                line_[used_]=0;Pose pose;
                if(paired_ && authenticate(line_,key_,nonce_,signHmac,pose)){
                    char ack[65];
                    if(replyMac(key_,nonce_,pose,panel,signHmac,ack)){
                        face.set(pose,pose==Pose::Neutral?0:2000,now);
                        peer_.printf("C3/1 OK %s %s %s\n",name(pose),panel?"panel-ready":"panel-missing",ack);
                    }
                }
                closePeer();memset(line_,0,sizeof(line_));return;
            }
            if(c<32||c>126||used_>=sizeof(line_)-1){closePeer();return;}
            line_[used_++]=char(c);
        }
    }
};
}
