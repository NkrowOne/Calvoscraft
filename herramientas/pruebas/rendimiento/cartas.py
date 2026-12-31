import subprocess
def c(x,z,g,sombra):
    f='font:"calvomatica:tarjetas",color:"white"'
    t='[{text:"\ue110",%s},{text:"\ue0f0",%s},{type:"object",object:"atlas",atlas:"minecraft:items",sprite:"minecraft:item/lantern",color:"white",shadow_color:%d},{text:"\ue0f1",%s}]'%(f,f,sombra,f)
    t=t.replace('\ue110','\ue106')
    return 'execute in minecraft:overworld run summon text_display %s 160 %s {Tags:["are"],Rotation:[%sf,0f],background:0,line_width:1000,brightness:{sky:15,block:15},text:%s,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[6f,6f,6f]}}'%(x,z,g,t)
v=0xA0060A18-(1<<32); n=0x01000000
o=[]
for i,g in enumerate((180,150,125)): o+= [c(594+i*4,612,g,v), c(594+i*4+0.0,612,g,v).replace(' 160 ',' 156 ').replace(str(v),str(n))]
print(subprocess.run(['python3','/home/user/Calvoscraft/herramientas/pruebas/rcon.py',*o],capture_output=True,text=True).stdout[-300:])
