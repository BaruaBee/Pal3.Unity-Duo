// Only capture a snapshot on UnityMain. Do not retain managed objects between polls.
static bool location(P owner,S& area,int& sid,int& pc){
    S file=str(field(owner,"_scriptFile"));
    sid=val(owner,"<ScriptId>k__BackingField");
    area="-";pc=0;
    auto slash=file.find_last_of("/\\");
    if(slash!=S::npos)file.erase(0,slash+1);
    for(char& c:file)if(c>='A'&&c<='Z')c+='a'-'A';
    if(file.size()!=7||file.substr(3)!=".sce")return false;
    area=file.substr(0,3);
    P pos=call(field(owner,"_scriptDataReader"),"get_Position");
    if(sizeOf(cls(pos))!=8)return false;
    int64_t offset=*static_cast<int64_t*>(object_unbox(pos));
    if(offset<=0||offset>10000000)return false;
    pc=int(offset);
    return true;
}
static S liveLabels(P view,int count){
    P list=field(view,"_buttons");
    Array buttons(field(list,"_items"));
    if(val(list,"_size")!=count||buttons.n<count)return "";
    S result;
    for(int j=0;j<count;j++){
        P body=field(buttons.at(j),"Body");
        S label=str(call(body,"get_text"));
        if(label.empty())return "";
        result+="\t"+label;
    }
    return result;
}
static void dialogueEvent(S& out,P dm){
    P dlg=field(dm,"_activeDialogue");
    P runner=field(dlg,"Item1");
    if(!runner||!field(dlg,"Item2"))return;
    S area;int sid,pc;
    if(location(runner,area,sid,pc))row(out,"DH",area,sid,pc);
}
#ifdef DUO_PAL3A
// Read the completed command without seeking or advancing the live script reader.
// Opcode 185 has two little-endian integer operands, stored in reverse order.
static S symbolLabels(P runner,int pc){
    P reader=field(runner,"_scriptDataReader");
    P stream=call(reader,"get_BaseStream");
    if(!stream)stream=call(field(reader,"_reader"),"get_BaseStream");
    Array bytes(field(stream,"_buffer"));
    if(bytes.step!=1||pc<12||pc>bytes.n||val(stream,"_origin",0)!=0)return "";
    uint8_t* p=bytes.bytes+pc-12;
    if(p[0]!=185||p[1]||p[2]||p[3])return "";
    uint32_t left,right;
    memcpy(&right,p+4,4);memcpy(&left,p+8,4);
    if(left>6||right>6)return "";
    return "\t"+as(int(700+left))+"\t"+as(int(700+right));
}
#endif
