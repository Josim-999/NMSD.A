import soundfile as sf, json, numpy as np
from kokoro_onnx import Kokoro
from script import SHOTS
k = Kokoro("k.onnx","voices.bin")
out={}
for i,(ch,kind,txt) in enumerate(SHOTS):
    if not txt: out[i]=0; continue
    s, sr = k.create(txt, voice="af_heart", speed=0.92, lang="en-us")
    sf.write(f"vo_{i:02d}.wav", s, sr); out[i]=len(s)/sr
    print(i, kind, round(len(s)/sr,1), flush=True)
json.dump(out, open("vo_dur.json","w"))
print("total speech", sum(out.values()))
