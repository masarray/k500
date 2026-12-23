#!/usr/bin/env python3
"""Android-only, conservative four-way MUSIC starting points; not speaker calibration."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/"tools"))
import k500_preset_lab as lab

def main(dest):
    donor=(Path(__file__).resolve().parents[2]/"resources/presets/01_FOCUS_ARTIST_BT.k500").read_bytes()
    dest.mkdir(parents=True,exist_ok=True)
    for label,sub,low,mid,high in (("2.5K",35,90,250,2500),("3.0K",40,100,300,3000),("4.0K",45,110,350,4000)):
        bands={"sub":(sub,low),"center":(low,mid),"surround":(mid,high),"main":(high,20000)}
        scalars={"top.music":15,"top.mic":0,"top.effect":0,"surround.delay_left_ms":0,"surround.delay_right_ms":0}
        for name in bands:
            for route in ("mic","music","reverb","echo"):scalars[f"{name}.{route}"]=60 if route=="music" else 0
            for channel in (("left_db","right_db") if name in ("main","surround") else ("output_db",)):scalars[f"{name}.{channel}"]=-15
        crossover={z:{"hpf_hz":h,"lpf_hz":l,"hpf_code":7,"lpf_code":7} for z,(h,l) in bands.items()}
        crossover["music"]={"hpf_hz":20,"lpf_hz":20000}
        eq={z:{"bands":{i:{"gain_db":0} for i in range(1,lab.EQ_SECTIONS[z][1]+1)}} for z in (*bands,"music")}
        raw,_=lab.apply_patch(donor,{"name":"PRO4 "+label,"scalars":scalars,"crossovers":crossover,"eq":eq})
        data=bytearray(raw); touched=set()
        # Verified live type fields mapped to file offset +8; mirror both footer and active selector.
        for i,z in enumerate(("main","surround","center","sub")):
            for delta in (0,2):lab.put_u8(data,0x34+i*0x14+delta,7,touched)
        # Known delay scalar offsets, mono and stereo; never alter protected alternate EQ blocks.
        for offset in range(0xD4,0xE0,2):lab.put_u16(data,offset,0,touched)
        data[lab.CHECKSUM_OFFSET]=0;data[lab.CHECKSUM_OFFSET]=(-sum(data))&255
        assert not lab.validate_bytes(data) and not lab.validate_device_slot_compatibility(data)
        assert all(a==b or i in touched or i==lab.CHECKSUM_OFFSET for i,(a,b) in enumerate(zip(raw,data)))
        for zone in bands:
            base,count=lab.EQ_SECTIONS[zone+"Alt"]
            end=base+(0x48 if count==7 else 0x38)
            assert data[base:end]==donor[base:end]
        slot=lab.build_device_slot_image(data)
        for i,z in enumerate(("main","surround","center","sub")):
            h,l=bands[z]
            assert slot[0x2c+i*0x14]==slot[0x2e+i*0x14]==7
            assert lab.u16(data,0xa0+i*8)==h and lab.u16(data,0xa4+i*8)==l
        (dest/f"PRO4_{label}.k500").write_bytes(data)
    print("3 PRO templates: LR24, matched edges, preserved Alt blocks, verified checksum and native projection")
if __name__=="__main__":main(Path(sys.argv[1]))
