import soundfile as sf, json, subprocess, os
from kokoro_onnx import Kokoro
from screenplay import S, VOICE
k = Kokoro("../k.onnx","../voices.bin")
os.makedirs("vo", exist_ok=True); dur={}
words=0
for i,sh in enumerate(S):
    for j,(who,txt) in enumerate(sh["lines"]):
        words+=len(txt.split())
        fn=f"vo/{i:02d}_{j}.wav"
        if os.path.exists(fn) and fn in dur: continue
        v,sp=VOICE[who]
        s,sr=k.create(txt, voice=v, speed=sp, lang="en-gb" if v.startswith("b") else "en-us")
        sf.write(fn, s, sr)
        if who in ("KING","MOURN"):
            f = "asetrate=24000*0.82,aresample=24000,atempo=1.2195,aecho=0.8:0.7:60:0.25" if who=="KING" else "asetrate=24000*0.92,aresample=24000,atempo=1.087,aecho=0.8:0.6:40:0.2"
            subprocess.run(["ffmpeg","-y","-loglevel","error","-i",fn,"-af",f,fn+".tmp.wav"],check=True); os.replace(fn+".tmp.wav",fn)
        info=sf.info(fn); dur[fn]=info.duration
json.dump(dur,open("vo_dur.json","w"))
print("lines",len(dur),"words",words,"speech",round(sum(dur.values())))
