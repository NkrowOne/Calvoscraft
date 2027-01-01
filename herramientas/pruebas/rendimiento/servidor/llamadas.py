# llamadas.py FICHERO.jfr [marcos] [n]: quién llama a los métodos trazados (-XX:StartFlightRecording=...,method-trace=Clase::metodo), leyendo poco a poco. JFR=ruta de jfr si no está en PATH
import subprocess,sys,collections,os,re
J=os.environ.get('JFR','jfr'); env={k:v for k,v in os.environ.items() if k not in('JAVA_TOOL_OPTIONS','_JAVA_OPTIONS')}
K=int(sys.argv[2]) if len(sys.argv)>2 else 6; N=int(sys.argv[3]) if len(sys.argv)>3 else 25
p=subprocess.Popen([J,'print','--stack-depth',str(K+6),'--events','jdk.MethodTrace',sys.argv[1]],stdout=subprocess.PIPE,env=env,text=True)
por=collections.defaultdict(collections.Counter); hil=collections.defaultdict(collections.Counter); seg=collections.defaultdict(collections.Counter)
m=h=t=None; st=[]; en=False
def corto(x):
    x=x.strip().split(' line:')[0]; x=re.sub(r'\(.*\)','',x); a=x.split('.'); return '.'.join(a[-2:])
for l in p.stdout:
    s=l.strip()
    if s.startswith('method = '): m=corto(s[9:])
    elif s.startswith('startTime = '): t=s[12:20]
    elif s.startswith('eventThread = '): h=re.sub(r'\d+','N',s.split('"')[1]) if '"' in s else '?'
    elif s.startswith('stackTrace = ['): en=True; st=[]
    elif en and s==']': en=False
    elif en:
        c=corto(s)
        if 'mixinextras' not in c and 'Lambda' not in c and '$$' not in c and c!='...': st.append(c)
    elif s=='}' and m:
        por[m][' < '.join(st[1:1+K])]+=1; hil[m][h]+=1; seg[m][t]+=1; m=None; st=[]
for nom,c in por.items():
    tot=sum(c.values()); print(f'== {nom}: {tot} llamadas; hilos {dict(hil[nom].most_common(4))}')
    for a,b in c.most_common(N): print(f'  {b:6d} {a}')
