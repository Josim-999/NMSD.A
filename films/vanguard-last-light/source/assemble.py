# Assemble all shots + finished mix into the 1080p master, then 4K upscale.
import sys, subprocess
sys.argv = ["x", "plan"]
exec(open("comic.py").read().split("if __name__")[0])
D = [d for d, _ in PLAN]; N = len(S)
inputs = []
for i in range(N): inputs += ["-i", f"shots/shot_{i:02d}.mp4"]
fc = ""; prev = "[0:v]"; acc = D[0]
for i in range(1, N):
    off = acc - XF; fc += f"{prev}[{i}:v]xfade=transition=fade:duration={XF}:offset={off:.3f}[v{i}];"; prev = f"[v{i}]"; acc = off + D[i]
fc += f"[{N}:a]loudnorm=I=-16:TP=-1.5:LRA=11[a]"
open("fc_epic.txt", "w").write(fc)
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", *inputs, "-i", "mix_epic.wav", "-filter_complex_script", "fc_epic.txt",
    "-map", prev, "-map", "[a]", "-c:v", "libx264", "-crf", "21", "-preset", "medium", "-tune", "animation", "-pix_fmt", "yuv420p",
    "-c:a", "aac", "-b:a", "192k", "-ar", "48000", "-movflags", "+faststart", "The-Vanguard-Last-Light-1080p.mp4"], check=True)
print("1080p done", flush=True)
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "The-Vanguard-Last-Light-1080p.mp4",
    "-vf", "scale=3840:2160:flags=lanczos,unsharp=5:5:0.6:5:5:0.0", "-c:v", "libx264", "-crf", "23", "-preset", "veryfast", "-tune", "animation",
    "-pix_fmt", "yuv420p", "-c:a", "copy", "-movflags", "+faststart", "The-Vanguard-Last-Light-4K.mp4"], check=True)
print("4K done", flush=True)
