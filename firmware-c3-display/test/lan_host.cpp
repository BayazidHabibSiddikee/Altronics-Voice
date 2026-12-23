#include "../src/lan_protocol.h"
#include <openssl/hmac.h>
#include <cassert>
#include <iostream>
#include <string>
#include <sys/socket.h>
#include <netinet/in.h>
#include <unistd.h>
using namespace altronics;
static bool sign(const uint8_t* key,const char* message,char* out){
    unsigned len=0;uint8_t digest[32];if(!HMAC(EVP_sha256(),key,16,reinterpret_cast<const unsigned char*>(message),strlen(message),digest,&len)||len!=32)return false;
    hexEncode(digest,32,out);return true;
}
static void writeLine(int fd,const std::string& value){
    std::string line=value+"\n";assert(send(fd,line.data(),line.size(),MSG_NOSIGNAL)==ssize_t(line.size()));
}
static std::string readLine(int fd){
    std::string line;char c;while(line.size()<100&&recv(fd,&c,1,0)==1&&c!='\n')line+=c;return line;
}
int main(){
    uint8_t key[16];for(int i=0;i<16;i++)key[i]=uint8_t(i);
    char sig[65];
    const char* nonce="00112233445566778899aabbccddeeff";
    assert(requestMac(key,nonce,Pose::Happy,sign,sig));
    Pose p;std::string line=std::string("C3/1 FACE happy ")+sig;
    assert(authenticate(line.c_str(),key,nonce,sign,p)&&p==Pose::Happy);
    assert(!authenticate(line.c_str(),key,"00112233445566778899aabbccddee00",sign,p));
    assert(!authenticate((line+" extra").c_str(),key,nonce,sign,p));
    assert(!authenticate("C3/1 FACE motor 90",key,nonce,sign,p));
    if(!privateV4(10,1)||privateV4(8,8)||privateV4(172,32)||!privateV4(172,31))return 2;
    int server=socket(AF_INET,SOCK_STREAM,0);assert(server>=0);
    sockaddr_in addr{};addr.sin_family=AF_INET;addr.sin_addr.s_addr=htonl(INADDR_LOOPBACK);addr.sin_port=0;
    assert(bind(server,reinterpret_cast<sockaddr*>(&addr),sizeof(addr))==0);
    socklen_t size=sizeof(addr);getsockname(server,reinterpret_cast<sockaddr*>(&addr),&size);assert(listen(server,1)==0);
    std::cout<<ntohs(addr.sin_port)<<std::endl;
    for(int i=0;i<7;i++){
        int fd=accept(server,nullptr,nullptr);assert(fd>=0);
        timeval timeout{3,0};setsockopt(fd,SOL_SOCKET,SO_RCVTIMEO,&timeout,sizeof(timeout));
        char challenge[33];snprintf(challenge,sizeof(challenge),"%032x",i+1);
        writeLine(fd,std::string("C3/1 ")+challenge);
        std::string request=readLine(fd);
        if(authenticate(request.c_str(),key,challenge,sign,p)){
            // At i=5 simulate a forged reply; at i=6 panel absent.
            bool panel=i!=6;char ack[65];assert(replyMac(key,challenge,p,panel,sign,ack));
            if(i==5)ack[0]=ack[0]=='0'?'1':'0';
            writeLine(fd,std::string("C3/1 OK ")+name(p)+(panel?" panel-ready ":" panel-missing ")+ack);
        }else assert(i==4);
        close(fd);
    }
    close(server);
}
