"""Original landscape and branding. Run at project root with numpy and Pillow."""
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import numpy as np
import random, math, os
from pathlib import Path

res=Path('app/src/main/res')
np.random.seed(647)
random.seed(421)
w,h=1920,1080
X=np.arange(w,dtype='float32')/w
Y=np.arange(h,dtype='float32')[:,None]/h

def gradient(y,stops):
    return np.stack([np.interp(y,[a[0] for a in stops],[a[1][k] for a in stops]) for k in range(3)],-1).astype('float32')

def noise(n,m):
    a=Image.fromarray(np.random.normal(size=(m,n)).astype('float32'))
    return np.asarray(a.resize((w,h),Image.Resampling.BICUBIC))

def jagged(s):
    return sum(np.interp(X,np.linspace(0,1,n),np.random.randn(n))*s*(19/n)**.63 for n in [19,43,82,148,282,521,997,1613])

def rgb(a):return Image.fromarray(np.clip(a,0,255).astype('uint8'))

a=gradient(Y,[(0,(6,17,42)),(.26,(18,47,80)),(.48,(36,92,131)),(.63,(87,154,177)),(.74,(169,199,187)),(1,(17,38,63))])+np.zeros((1,w,1),'float32')
# Veils of light, broad on the left, quiet behind the clock.
for n in range(3):
    ribbon=.18+.12*n+.25*X+.09*np.sin(X*5+n*.45-1.6)+.014*np.sin(8*X)
    light=np.exp(-((Y-ribbon)/(.085+.04*n))**2)*np.exp(-((X-.05)/.35)**2)
    a+=light[...,None]*[1,17,15]
moon=(.828,.321)
r2=((X-moon[0])*w/h)**2+(Y-moon[1])**2
a+=np.exp(-r2/.054)[...,None]*[20,23,25]+np.exp(-r2/.005)[...,None]*[53,52,35]
a+=np.exp(-((X-.78)**2/.08+(Y-.69)**2/.022))[...,None]*[65,24,6]
a+=((noise(18,9)*2+noise(55,18)+noise(120,32)*.5)*np.minimum(Y*1.5,1))[...,None]
sky=rgb(a)
stars=Image.new('RGB',(w,h));d=ImageDraw.Draw(stars)
for i in range(900):
    x=random.randrange(0,w);y=random.randrange(0,615);v=random.random()**2*(1-y/650)
    radius=random.choice([0,0,0,1,1,2]);c=round(v*random.uniform(70,235))
    d.ellipse((x-radius,y-radius,x+radius,y+radius),(c,c,min(255,int(c*1.2)))) if radius else d.point((x,y),(c,c,c))
    if v>.69 and i%5==0:
        d.line((x-4,y,x+4,y),(80,105,120));d.line((x,y-5,x,y+5),(80,105,120))
light=np.array(stars.filter(ImageFilter.GaussianBlur(.55)),dtype='float32')
a+=light+np.array(stars.filter(ImageFilter.GaussianBlur(3)),dtype='float32')*1.65
# A small warm moon with subtle variations.
mooncolor=np.array([255,248,219])+((noise(144,86)*3+noise(50,30)*3)-4)[...,None]
m=np.clip((.033-np.sqrt(r2))*h+1,0,1)[...,None]
a=a*(1-m)+mooncolor*m
cloud=np.maximum(0,.44*noise(9,29)+.31*noise(16,60)+.19*noise(36,115)+.1*noise(95,180)-.32)
a+=(cloud*np.exp(-((Y-.48)/.105)**2))[...,None]*[23,20,20]
# Layered ridges and light at the valley floor.
water=795
layers=[
([(0,.49),(.1,.425),(.18,.53),(.28,.45),(.38,.53),(.42,.55),(.5,.57),(.58,.54),(.73,.49),(.78,.55),(.88,.435),(.91,.48),(1,.40)],(57,104,142),(151,183,180),.012),
([(0,.39),(.048,.47),(.13,.52),(.18,.57),(.235,.525),(.38,.62),(.47,.587),(.58,.6),(.68,.53),(.76,.61),(.85,.526),(.92,.48),(1,.54)],(36,80,119),(111,160,171),.011),
([(0,.435),(.08,.53),(.15,.565),(.27,.61),(.34,.593),(.48,.68),(.61,.635),(.72,.667),(.81,.60),(.91,.55),(1,.455)],(20,59,96),(72,130,156),.008),
([(0,.51),(.13,.57),(.24,.66),(.36,.64),(.53,.71),(.66,.695),(.8,.67),(.9,.60),(1,.535)],(11,45,79),(39,95,120),.006),
([(0,.53),(.1,.62),(.22,.657),(.36,.70),(.50,.735),(.65,.726),(.79,.72),(.84,.684),(.91,.64),(1,.57)],(7,33,60),(16,59,87),.005)]
for k,(pts,c0,c1,s) in enumerate(layers):
    line=np.interp(X,*zip(*pts))+jagged(s)
    if k>2:line-=np.abs(np.random.randn(w))*.002
    depth=np.clip((Y-line)/(.753-line),0,1)
    ridge=np.array(c0)+(np.array(c1)-np.array(c0))*depth[...,None]**1.55
    ridge+=np.exp(-((X-.78)**2/.074))[None,:,None]*16*(1-k/4)*np.array([1,.85,.68])
    a=np.where((Y>=line)[...,None],ridge,a).astype('float32')
# Wind ripples, scattered reflections and small spits of pine forest.
index=np.arange(water,h)
ripples=noise(42,680)[water:];extra=noise(110,900)[water:]
depth=(index[:,None]-water)/(h-water)
mirror=(2*water-index[:,None]+(ripples*7+extra*1.5)*(.1+depth*3)).astype(int)
reflection=a[np.minimum(water-1,mirror),np.arange(w)]
base=gradient(depth,[(0,(60,134,160)),(.42,(17,61,98)),(1,(4,17,35))])
a[water:]=reflection*.52+base*.48+((ripples+extra*.35)*2)[...,None]
glint=np.exp(-((X-.80)/(.045+depth*.16))**2)*np.maximum(0,ripples*.8+.35*extra-.1)*(1-depth)**3
a[water:]+=glint[...,None]*[79,76,48]
canvas=rgb(a)

def pine(draw,x,y,t,col):
    if t<3:draw.line((x,y-t,x,y),fill=col);return
    lean=random.uniform(-.08,.08)*t
    draw.line((x,y,x+lean,y-t),fill=col,width=max(1,int(t/42)))
    for sign in (-1,1):
        pts=[(x+lean,y-t)]
        for j in range(1,18):
            p=j/19;cx=x+lean*(1-p);cy=y-t*(1-p)
            reach=sign*t*random.uniform(.088,.20)*p**.76
            pts.extend([(cx+reach,cy+t*.045),(cx+.38*reach,cy+t*.033)])
        pts.append((x,y));draw.polygon(pts,fill=col)

for side,end,top,bottom,height,col in [(1,.31,625,816,23,(9,38,63)),(-1,.27,647,828,21,(10,40,63)),(1,.18,685,887,60,(6,23,45)),(-1,.137,720,910,68,(5,23,44)),(-1,.084,753,1090,180,(3,15,32)),(1,.126,840,1100,255,(3,14,29))]:
    dw=ImageDraw.Draw(canvas);width=int(end*w);xx=np.arange(width);v=xx/width
    ridge=top+(bottom-top)*v**.72+(jagged(.012)[:width]*h)*(1-v)
    if side<0:xx=w-1-xx
    dw.polygon(list(zip(xx,ridge))+[(xx[-1],bottom),(xx[0],bottom)],fill=col)
    for ix in range(width):
        t=random.uniform(.1,1)*height*(1-v[ix])**.8
        if ix%max(1,int(t/10))==0:pine(dw,int(xx[ix]),ridge[ix]+3,t+3,col)
    if height<80:
        dw.line((xx[0],bottom,xx[-1],bottom),fill=(32,67,89),width=1)
        for j in range(32):
            x=random.choice(xx);y=bottom+random.expovariate(.12)
            dw.line((x,y,x+random.randint(12,59),y),fill=col,width=random.choice([1,1,2]))
shade=1-.22*np.exp(-((X-.5)/.26)**2-((Y-.40)/.43)**2)-.18*(np.abs(X-.5)*2)**2-.25*np.clip((Y-.78)/.22,0,1)
final=rgb(np.asarray(canvas)*shade[...,None]+np.random.normal(0,1.35,(h,w,1)))
final.save(res/'drawable-nodpi'/'dusk.jpg',quality=93,subsampling=0,optimize=True)
from branding import render
render()
