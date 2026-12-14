"""Local sampler. Requires OpenCV and JDK. Only the top part of each frame is sent to Java through memory."""
from pathlib import Path
import cv2, sys, os, subprocess, struct
cv2.setNumThreads(1)
root=Path(__file__).resolve().parents[1]
height=int(sys.argv[2])
runner='MatchTest' if '--match' in sys.argv else 'VideoTest'
folder=root/'build'/('replay-'+str(height)+'-'+runner)
folder.mkdir(parents=True,exist_ok=True)
jdk=Path(os.environ['JAVA_HOME'])/'bin'
src=root/'app/src/main/java/cn/qike/dou'
files=[src/(n+'.java') for n in ('DotReader','NameReader','SideLock','Cooldown','RoundReader')]
subprocess.run([str(jdk/'javac.exe'),'-d',str(folder),'-encoding','UTF-8',*files,root/'tests'/'TestName.java',root/'tests'/(runner+'.java')],check=True)
gap=int(sys.argv[3]) if len(sys.argv)>3 else 80
cap=cv2.VideoCapture(sys.argv[1])
if not cap.isOpened():raise RuntimeError('Cannot decode video')
fps=cap.get(cv2.CAP_PROP_FPS)
sw=int(cap.get(cv2.CAP_PROP_FRAME_WIDTH))
sh=int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
width=int((sw*height/sh)/2+.5)*2
p=subprocess.Popen([str(jdk/'java.exe'),'-Dfile.encoding=UTF-8','-cp',str(folder),'cn.qike.dou.'+runner,str(width),str(height),str(fps),str(gap)],stdin=subprocess.PIPE)
# Discard all game pixels below the HUD. Do not write source frames to disk.
while True:
    ok,im=cap.read()
    if not ok:break
    # Variable-rate video can contain presentation gaps even when advertised as 30 fps.
    p.stdin.write(struct.pack('>q',round(cap.get(cv2.CAP_PROP_POS_MSEC))))
    top=cv2.resize(im[:sh//4],(width,height//4),interpolation=cv2.INTER_LINEAR)[:height//5] if sh%4==0 and height%4==0 else cv2.resize(im,(width,height),interpolation=cv2.INTER_LINEAR)[:height//5]
    p.stdin.write(cv2.cvtColor(top,cv2.COLOR_BGR2RGBA).tobytes())
cap.release()
p.stdin.close()
sys.exit(p.wait())
