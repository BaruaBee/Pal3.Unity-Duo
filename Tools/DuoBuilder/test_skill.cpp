// Compile with and without -DDUO_PAL3A. Model the v0.99 immutable snapshot.
#include <cassert>
#include <cstring>
#include <initializer_list>
using P=void*;
struct Skill { int id,uses; };
struct Actor {
    int cached=-1;
    int capture(const Skill& skill){
        if(cached<0)cached=skill.uses;
        return cached;
    }
};
static int val(P obj,const char* name,int fallback){
    if(!obj)return fallback;
    auto* skill=static_cast<Skill*>(obj);
    if(!std::strcmp(name,"Id"))return skill->id;
    assert(!std::strcmp(name,"Uses"));
    return skill->uses;
}
static void call(P obj,const char* name,std::initializer_list<P> args){
    assert(!std::strcmp(name,"RecordSkillUse")&&args.size()==2);
    auto* skill=static_cast<Skill*>(*args.begin());
    int limit=*static_cast<int*>(*(args.begin()+1));
#ifdef DUO_PAL3A
    assert(limit==65535);
#else
    assert(limit==255);
#endif
    assert(skill->uses<limit);
    ++skill->uses;
    static_cast<Actor*>(obj)->cached=-1;
}
#include "../../DuoShared/SkillPractice.h"

int main(){
    SkillPractice practice;
    Actor a,b;
    Skill fire{301,10},water{302,7},other{301,21};
    auto sample=[&](){
        practice.sample(0,&a,&fire);
        practice.sample(0,&a,&water);
        practice.sample(1,&b,&other);
    };
    sample();
    assert(fire.uses==10&&water.uses==7&&other.uses==21);
    ++fire.uses;
    assert(a.capture(fire)==11);
    sample();
    assert(a.capture(fire)==15); // settlement must see the boosted count
    sample();
    assert(fire.uses==15&&water.uses==7&&other.uses==21);
    water.uses+=2;
    ++other.uses;
    sample();
    assert(fire.uses==15&&water.uses==17&&other.uses==26);
    practice.reset(); // disabled or new battle
    fire.uses+=3;
    sample();
    assert(fire.uses==18);
    fire.uses=0;
    sample();
    ++fire.uses;
    sample();
    assert(fire.uses==5);
#ifdef DUO_PAL3A
    practice.reset();
    fire.uses=10000;
    sample();
    ++fire.uses;
    sample();
    assert(fire.uses==10005);
#endif
    practice.reset();
    fire.uses=SkillPractice::maximum-2;
    sample();
    ++fire.uses;
    sample();
    sample();
    assert(fire.uses==SkillPractice::maximum);
}
