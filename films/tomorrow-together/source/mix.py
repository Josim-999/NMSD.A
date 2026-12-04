import numpy as np, soundfile as sf, subprocess, film
SR=44100; XF=0.6
D=[film.DUR[i] for i in range(8)]
starts=[0.0]
for d in D[:-1]: starts.append(starts[-1]+d-XF)
total=starts[-1]+D[-1]
# --- music: I-V-vi-IV in C, warm pad + gentle piano arpeggio
def note(m): return 440*2**((m-69)/12)
chords=[[48,55,60,64,67],[43,50,55,59,62],[45,52,57,60,64],[41,48,53,57,60]]
n=int(total*SR); t=np.arange(n)/SR; music=np.zeros(n)
CH=4.0
for ci in range(int(total/CH)+1):
    ch=chords[ci%4]; s0=int(ci*CH*SR); s1=min(n,int((ci+1)*CH*SR+SR))
    if s0>=n: break
    tt=np.arange(s1-s0)/SR
    env=np.minimum(1,tt/1.2)*np.minimum(1,np.maximum(0,(CH+1-tt))/1.2)
    for m in ch:
        f=note(m)
        music[s0:s1]+=0.035*env*(np.sin(2*np.pi*f*tt)+0.3*np.sin(2*np.pi*2*f*tt+0.5))*(1+0.15*np.sin(2*np.pi*0.3*tt))
    # arpeggio: 8 notes per chord
    arp=[ch[2]+12,ch[3]+12,ch[4]+12,ch[3]+12,ch[2]+24,ch[4]+12,ch[3]+12,ch[4]+12]
    for k,m in enumerate(arp):
        a0=s0+int(k*CH/8*SR); L=int(1.6*SR); a1=min(n,a0+L)
        if a0>=n: continue
        ta=np.arange(a1-a0)/SR; f=note(m)
        music[a0:a1]+=0.05*np.exp(-ta*2.8)*(np.sin(2*np.pi*f*ta)+0.25*np.sin(2*np.pi*2*f*ta)+0.08*np.sin(2*np.pi*3*f*ta))
# simple reverb (multi-tap feedback delays)
rev=music.copy()
for dl,g in [(0.113,0.35),(0.171,0.3),(0.237,0.25),(0.311,0.2)]:
    k=int(dl*SR); tmp=np.zeros(n); tmp[k:]=music[:-k]*g; rev+=tmp
music=rev
fade=np.minimum(1,np.minimum(t/2.0,(total-t)/3.0)); music*=fade
# --- narration placed per scene, with ducking
vo=np.zeros(n); duck=np.ones(n)
for i in range(1,7):
    s,sr=sf.read(f"vo{i}.wav")
    s=np.interp(np.arange(int(len(s)*SR/sr))*sr/SR, np.arange(len(s)), s)
    a=int((starts[i]+1.1)*SR); b=min(n,a+len(s)); vo[a:b]+=s[:b-a]*0.95
    d0=max(0,a-int(0.3*SR)); duck[d0:b+int(0.4*SR)]=0.55
duck=np.convolve(duck,np.ones(4410)/4410,mode='same')
mixd=music*duck+vo
mixd/=max(1e-6,np.abs(mixd).max())/0.9
sf.write("mix.wav",np.stack([mixd,mixd],1),SR)
print("total",total,"starts",starts)
# --- video crossfades
inputs=[];
for i in range(8): inputs+=["-i",f"scene_{i}.mp4"]
fc=""; prev="[0:v]"; acc=D[0]
for i in range(1,8):
    off=acc-XF; out=f"[v{i}]"
    fc+=f"{prev}[{i}:v]xfade=transition=fade:duration={XF}:offset={off:.3f}{out};"; prev=out; acc=off+D[i]
fc=fc.rstrip(";")
subprocess.run(["ffmpeg","-y","-loglevel","error",*inputs,"-i","mix.wav","-filter_complex",fc,"-map",prev,"-map","8:a",
  "-c:v","libx264","-crf","18","-preset","medium","-pix_fmt","yuv420p","-c:a","aac","-b:a","192k","-movflags","+faststart","-shortest","Tomorrow-Together.mp4"],check=True)
