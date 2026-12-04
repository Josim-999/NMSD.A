import sys, soundfile as sf
from kokoro_onnx import Kokoro
k = Kokoro("k.onnx","voices.bin")
lines = [
 "Some people imagine the future with fear. Let's imagine it with hope.",
 "A doctor's skill, carried to every village, every hour of the day.",
 "Farms that waste nothing. Cities that breathe. A planet we can heal.",
 "No language, no distance, keeping people apart.",
 "Tools that don't replace our imagination. They set it free.",
 "The future isn't something that happens to us. It's something we build. Together.",
]
for i,l in enumerate(lines,1):
    s, sr = k.create(l, voice="af_heart", speed=0.9, lang="en-us")
    sf.write(f"vo{i}.wav", s, sr); print(i, len(s)/sr)
