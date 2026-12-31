#pragma once
#include <cstdint>
#include <unordered_map>

// UnityMain only. Keep counters, never managed references, between samples.
class SkillPractice {
    std::unordered_map<std::uint64_t,int> previous;
public:
    static constexpr int flag=0x400000;
#ifdef DUO_PAL3A
    static constexpr int maximum=65535;
#else
    static constexpr int maximum=255;
#endif
    void reset(){previous.clear();}

    void sample(int hero,P actor,P skill){
        const int id=val(skill,"Id",-1),count=val(skill,"Uses",-1);
        if(id<0||count<0||count>maximum)return;
        const auto key=(std::uint64_t(hero)<<32)|std::uint32_t(id);
        auto entry=previous.emplace(key,count);
        int& last=entry.first->second;
        const int delta=count-last;
        last=count;
        if(delta<=0||count==maximum)return;

        // A direct Uses write leaves CaptureSkills() cached at the unboosted
        // count. RecordSkillUse invalidates it without replaying the cast.
        int limit=maximum;
        for(int i=0;i<4*delta&&i<maximum-count;i++)
            call(actor,"RecordSkillUse",{skill,&limit});
        last=val(skill,"Uses",count);
    }
};
