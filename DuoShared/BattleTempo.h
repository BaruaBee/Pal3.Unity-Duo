// UnityMain only. The user setting owns global speed in v0.90.
// Battle 1x follows it, 2x and 3x are absolute temporary overrides.
static void tempo(P game,int rate){
    static float applied=0.f;
    if(!game){applied=0.f;return;}
    if(!clockClass||(!applied&&rate==1))return;
    P settings=field(game,"_gameSettings");
    P speed=call(settings,"get_GameSpeed");
    P time=invoke(clockClass,nullptr,"get_timeScale");
    if(sizeOf(cls(speed))!=4||sizeOf(cls(time))!=4)return;
    float base=*static_cast<float*>(object_unbox(speed));
    float current=*static_cast<float*>(object_unbox(time));
    // Do not resume paused time or overwrite an unrelated cutscene override.
    if(base<1.f||base>2.f||current<=0.f)return;
    if(current!=base&&current!=applied){applied=0.f;return;}
    float target=rate==1?base:static_cast<float>(rate);
    if(current!=target)invoke(clockClass,nullptr,"set_timeScale",{&target});
    applied=rate==1?0.f:target;
}
