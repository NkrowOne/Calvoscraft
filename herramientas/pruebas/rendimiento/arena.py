# arena.py ESCENARIO: pone en el mundo normal, en 600 Y 600, las piezas de un escenario (sin sus bloques), para verlo y medirlo
import json,sys,subprocess
d=json.load(open('/home/user/Calvoscraft/mod/src/main/resources/calvoscraft/juegos.json'))[sys.argv[1]]
dy=150-d['suelo']; o=[]
for q in d['piezas']:
    e=q['escala']
    o.append('execute in minecraft:overworld run summon item_display %.2f %.2f %.2f {Tags:["are"],Rotation:[%sf,0f],view_range:2f,width:%sf,height:%sf,brightness:{sky:15,block:15},item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"calvoscraft:juego/%s"}},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,%sf,0f],scale:[%sf,%sf,%sf]}}'%(600+q['x'],q['y']+dy-1.5*e,600+q['z'],q['giro'],3*e*1.42,3*e,q['cual'],1.5*e,e,e,e))
for i in range(0,len(o),20): subprocess.run(['python3','/home/user/Calvoscraft/herramientas/pruebas/rcon.py',*o[i:i+20]],stdout=subprocess.DEVNULL)
print(len(o))
