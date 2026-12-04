import numpy as np, soundfile as sf, subprocess, json, sys
sys.argv=[sys.argv[0],"plan"]
import film10
from script import SHOTS
SR=44100; XF=0.8
D=film10.DURS
starts=[0.0]
for d in D[:-1]: starts.append(starts[-1]+d-XF)
total=starts[-1]+D[-1]; n=int(total*SR); t=np.arange(n)/SR
def note(m): return 440*2**((m-69)/12)
PROGS=[ [[48,55,60,64,67],[43,50,55,59,62],[45,52,57,60,64],[41,48,53,57,60]],   # I V vi IV
        [[45,52,57,60,64],[41,48,53,57,60],[48,55,60,64,67],[43,50,55,59,62]],   # vi IV I V
        [[41,48,53,57,64],[43,50,55,59,62],[48,55,60,64,67],[48,55,60,64,67]],   # IV V I I
        [[48,55,60,64,71],[45,52,57,60,64],[41,48,53,57,60],[43,50,55,59,62]] ]
music=np.zeros(n)
# chapter index per time
chap_of=[]; c=-1
for i,(ch,k,txt) in enumerate(SHOTS):
    if ch: c+=1
    chap_of.append(c)
CH=4.0; ci=0; tt0=0.0
while tt0<total:
    shot=max(i for i in range(len(starts)) if starts[i]<=tt0)
    cc=chap_of[shot]; prog=PROGS[cc%4]; shift=[0,2,-3,5,0,-2,3,0,2,-3,5,0,-2,0,0][cc%15]
    ch=[m+shift for m in prog[ci%4]]
    s0=int(tt0*SR); s1=min(n,int((tt0+CH+1.5)*SR)); L=s1-s0; tt=np.arange(L)/SR
    env=np.minimum(1,tt/1.5)*np.clip((CH+1.5-tt)/1.5,0,1)
    for m in ch:
        f=note(m); music[s0:s1]+=0.03*env*(np.sin(2*np.pi*f*tt)+0.3*np.sin(2*np.pi*2.003*f*tt)+0.12*np.sin(2*np.pi*3*f*tt))*(1+0.2*np.sin(2*np.pi*0.25*tt+m))
    fb=note(ch[0]-12); music[s0:s1]+=0.05*env*np.sin(2*np.pi*fb*tt)
    dens = 8 if cc%3 else 4
    arp=[ch[2]+12,ch[3]+12,ch[4]+12,ch[3]+12,ch[2]+24,ch[4]+12,ch[3]+12,ch[4]+12]
    for k in range(dens):
        m=arp[(k*8//dens)%8]; a0=s0+int(k*CH/dens*SR); a1=min(n,a0+int(1.8*SR))
        if a0>=n: continue
        ta=np.arange(a1-a0)/SR; f=note(m)
        music[a0:a1]+=0.045*np.exp(-ta*2.5)*(np.sin(2*np.pi*f*ta)+0.25*np.sin(2*np.pi*2*f*ta)+0.06*np.sin(2*np.pi*3*f*ta))
    ci+=1; tt0+=CH
rev=music.copy()
for dl,g in [(0.113,0.35),(0.171,0.3),(0.237,0.25),(0.311,0.2),(0.43,0.12)]:
    k=int(dl*SR); tmp=np.zeros(n); tmp[k:]=music[:-k]*g; rev+=tmp
music=rev*np.minimum(1,np.minimum(t/3.0,(total-t)/4.0))
vo=np.zeros(n); duck=np.ones(n)
VO=json.load(open("vo_dur.json"))
for i,(ch,kind,txt) in enumerate(SHOTS):
    if not txt: continue
    s,sr=sf.read(f"vo_{i:02d}.wav")
    s=np.interp(np.arange(int(len(s)*SR/sr))*sr/SR,np.arange(len(s)),s)
    a=int((starts[i]+film10.VO_START(i))*SR); b=min(n,a+len(s)); vo[a:b]+=s[:b-a]
    duck[max(0,a-int(0.4*SR)):b+int(0.5*SR)]=0.5
duck=np.convolve(duck,np.ones(8820)/8820,mode='same')
mix=music*duck+vo; mix/=np.abs(mix).max()/0.9
sf.write("mix10.wav",np.stack([mix,mix],1),SR)
print("total",total)
# concat with crossfades via xfade chain
N=len(SHOTS); inputs=[]
for i in range(N): inputs+=["-i",f"shot_{i:02d}.mp4"]
fc=""; prev="[0:v]"; acc=D[0]
for i in range(1,N):
    off=acc-XF; fc+=f"{prev}[{i}:v]xfade=transition=fade:duration={XF}:offset={off:.3f}[v{i}];"; prev=f"[v{i}]"; acc=off+D[i]
open("fc.txt","w").write(fc.rstrip(";"))
subprocess.run(["ffmpeg","-y","-loglevel","error",*inputs,"-i","mix10.wav","-filter_complex_script","fc.txt","-map",prev,"-map",f"{N}:a",
  "-c:v","libx264","-crf","20","-preset","medium","-pix_fmt","yuv420p","-c:a","aac","-b:a","192k","-movflags","+faststart","-shortest","Tomorrow-Together-10min.mp4"],check=True)
