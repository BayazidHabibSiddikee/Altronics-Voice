#pragma once
#include <stdint.h>
#include <initializer_list>
#include <string.h>

namespace altronics {
enum class Pose : uint8_t { Neutral, Happy, Sad, Thinking };
inline const char* name(Pose p) {
    switch (p) {
        case Pose::Happy: return "happy";
        case Pose::Sad: return "sad";
        case Pose::Thinking: return "thinking";
        default: return "neutral";
    }
}
inline bool parsePose(const char* s, Pose& p) {
    for (Pose v : {Pose::Neutral, Pose::Happy, Pose::Sad, Pose::Thinking}) {
        if (strcmp(s, name(v)) == 0) { p = v; return true; }
    }
    return false;
}
constexpr uint32_t MaxDuration = 10000;
class FaceState {
    Pose base_ = Pose::Neutral, transient_ = Pose::Neutral;
    uint32_t start_ = 0, duration_ = 0;
public:
    Pose tick(uint32_t now) {
        if (duration_ && uint32_t(now - start_) >= duration_) duration_ = 0;
        return duration_ ? transient_ : base_;
    }
    bool set(Pose pose, uint32_t duration, uint32_t now) {
        if (duration > MaxDuration) return false;
        tick(now);
        if (!duration) { base_ = pose; duration_ = 0; }
        else { transient_ = pose; start_ = now; duration_ = duration; }
        return true;
    }
    void reset() { base_ = Pose::Neutral; duration_ = 0; }
};
// Serial bench grammar: face <expression> <duration-ms>; no other commands.
inline bool parseCommand(const char* line, Pose& pose, uint32_t& duration) {
    if (strncmp(line, "face ", 5) != 0) return false;
    line += 5;
    char term[16] = {};
    size_t i = 0;
    while (*line && *line != ' ') {
        if (i == sizeof(term)-1) return false;
        term[i++] = *line++;
    }
    if (*line++ != ' ' || !*line) return false;
    Pose candidate;
    if (!parsePose(term, candidate)) return false;
    uint32_t ms = 0;
    while (*line) {
        if (*line < '0' || *line > '9') return false;
        ms = ms * 10 + uint32_t(*line++ - '0');
        if (ms > MaxDuration) return false;
    }
    pose = candidate; duration = ms; return true;
}
}
