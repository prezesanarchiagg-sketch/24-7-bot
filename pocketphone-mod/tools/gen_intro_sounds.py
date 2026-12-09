import numpy as np, wave, subprocess, os, sys
R = 44100
out = sys.argv[1]
rng = np.random.default_rng(7)
def t(sec): return np.arange(int(R*sec))/R
def env(n, a=0.01, r=0.2):
    e = np.ones(n); ai=int(R*a); ri=int(R*r)
    if ai: e[:ai]=np.linspace(0,1,ai)
    if ri: e[-ri:]*=np.linspace(1,0,ri)
    return e
def lp(x, k):  # simple one-pole lowpass, k in (0,1)
    y=np.empty_like(x); acc=0.0
    for i,v in enumerate(x): acc+= k*(v-acc); y[i]=acc
    return y
def save(name, x):
    x = x/ (np.max(np.abs(x))+1e-9) * 0.9
    p = os.path.join(out, name)
    with wave.open(p+'.wav','w') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(R)
        w.writeframes((x*32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg','-loglevel','error','-y','-i',p+'.wav','-c:a','libvorbis','-q:a','4',p+'.ogg'],check=True)
    os.remove(p+'.wav')

# glitch: bitcrushed chopped tones and noise bursts
def glitch(seed, dur):
    g = np.random.default_rng(seed); n=int(R*dur); x=np.zeros(n); i=0
    while i<n:
        L=int(R*g.uniform(0.01,0.07)); seg=t(L/R)
        kind=g.integers(0,3)
        if kind==0: s=np.sign(np.sin(2*np.pi*g.uniform(200,2400)*seg))
        elif kind==1: s=g.uniform(-1,1,L)
        else: s=np.sin(2*np.pi*g.uniform(60,900)*seg*(1+seg*g.uniform(-8,8)))
        step=g.integers(1,40); s=np.repeat(s[::step],step)[:L]
        s=np.round(s*g.integers(2,8))/8
        x[i:i+L]=s[:max(0,min(L,n-i))]*g.uniform(0.3,1.0)
        i+=L+int(R*g.uniform(0,0.03))
    return x*env(n,0.002,0.05)
save('glitch1', glitch(1,0.6)); save('glitch2', glitch(2,1.2)); save('glitch3', glitch(3,0.35))

# whoosh: filtered noise with rising/falling sweep
n=int(R*2.5); noise=rng.uniform(-1,1,n); tt=t(2.5)
k=0.02+0.25*np.sin(np.pi*tt/2.5)**2
y=np.empty(n); acc=0
for i in range(n): acc+=k[i]*(noise[i]-acc); y[i]=acc
save('whoosh', y*np.sin(np.pi*tt/2.5)**1.5)

# falling wind: long roaring descent with pitch drop rumble
n=int(R*4); tt=t(4); noise=rng.uniform(-1,1,n)
roar=lp(noise,0.08)*(0.3+0.7*tt/4)
rumble=np.sin(2*np.pi*(90-50*tt/4)*tt)*0.4*(tt/4)
save('fall', (roar+rumble)*env(n,0.3,0.05))

# impact: deep boom + crack + debris
n=int(R*3); tt=t(3)
boom=np.sin(2*np.pi*(55*np.exp(-tt*1.5)+28)*tt)*np.exp(-tt*1.6)
crack=rng.uniform(-1,1,n)*np.exp(-tt*25)
debris=lp(rng.uniform(-1,1,n),0.15)*np.exp(-tt*2.5)*0.5
save('impact', boom*1.2+crack*0.8+debris)

# heartbeat: two thumps
n=int(R*1.2); x=np.zeros(n)
for st in (0.0,0.28):
    s=int(R*st); L=int(R*0.25); tt2=t(0.25)
    x[s:s+L]+=np.sin(2*np.pi*(60*np.exp(-tt2*6)+35)*tt2)*np.exp(-tt2*14)*(1 if st==0 else 0.7)
save('heartbeat', x)

# static: radio static with crackle
n=int(R*1.5); tt=t(1.5); s=rng.uniform(-1,1,n)*0.4
cr=(rng.random(n)<0.002)*rng.uniform(-1,1,n)*3
save('static', (s+cr)*env(n,0.05,0.3))

# boot: digital power-up chime (rising arpeggio + pad)
n=int(R*2.2); tt=t(2.2); x=np.zeros(n)
for j,f in enumerate([261.6,329.6,392.0,523.3,659.3]):
    s=int(R*j*0.12); L=n-s; tt2=t(L/R)
    x[s:]+=np.sin(2*np.pi*f*tt2)*np.exp(-tt2*2.2)*0.5 + np.sign(np.sin(2*np.pi*f*2*tt2))*np.exp(-tt2*9)*0.08
x+=np.sin(2*np.pi*130.8*tt)*0.15*np.sin(np.pi*tt/2.2)
save('boot', x)

# riser: tension build (rising saw + noise)
n=int(R*3); tt=t(3); f=80*2**(tt*1.6)
ph=2*np.pi*np.cumsum(f)/R; saw=2*((ph/(2*np.pi))%1)-1
save('riser', lp(saw,0.1)*(tt/3)**2 + rng.uniform(-1,1,n)*0.15*(tt/3)**3)

# wake: soft dreamy pad with breath
n=int(R*3.5); tt=t(3.5)
pad=sum(np.sin(2*np.pi*f*tt+np.sin(tt*0.7+i))*a for i,(f,a) in enumerate([(220,0.4),(277.2,0.3),(329.6,0.3),(440,0.15)]))
breath=lp(rng.uniform(-1,1,n),0.05)*np.sin(np.pi*np.clip((tt-1.8)/1.2,0,1))**2*2
save('wake', pad*np.sin(np.pi*tt/3.5)+breath)

# beep: UI scan beeps
n=int(R*0.9); x=np.zeros(n)
for j,f in enumerate([1200,1500,1800]):
    s=int(R*j*0.22); L=int(R*0.09); x[s:s+L]+=np.sin(2*np.pi*f*t(0.09))*env(L,0.005,0.03)
save('beep', x)

# warp: swirling phaser sweep
n=int(R*2.5); tt=t(2.5); f=200+600*np.sin(np.pi*tt/2.5)
ph=2*np.pi*np.cumsum(f)/R
x=np.sin(ph)*np.sin(2*np.pi*7*tt)+np.sin(ph*1.5+np.sin(2*np.pi*3*tt)*3)*0.5
save('warp', x*np.sin(np.pi*tt/2.5))

# shutter: camera shutter click + motor
n=int(R*0.5); tt=t(0.5)
x=rng.uniform(-1,1,n)*np.exp(-tt*80)+np.sin(2*np.pi*150*tt)*np.exp(-tt*20)*0.3
x[int(R*0.12):]+=rng.uniform(-1,1,n-int(R*0.12))*np.exp(-t((n-int(R*0.12))/R)*90)*0.7
save('shutter', x)

# bass drop: cinematic sub hit
n=int(R*2.5); tt=t(2.5)
save('bassdrop', np.sin(2*np.pi*(120*np.exp(-tt*3)+32)*tt)*np.exp(-tt*1.2) + np.tanh(3*np.sin(2*np.pi*40*tt))*np.exp(-tt*4)*0.3)
print(sorted(os.listdir(out)))
