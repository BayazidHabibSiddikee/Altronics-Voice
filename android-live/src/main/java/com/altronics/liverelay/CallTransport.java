package com.altronics.liverelay;

interface CallTransport {
    void connect();
    void capture(byte[] pcm);
    void hangup();
}
