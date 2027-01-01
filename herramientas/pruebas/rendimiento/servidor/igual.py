# igual.py DIR_A DIR_B: compara lo que recibió el cliente de Bedrock en dos pasadas (start_game, item_registry...)
import json,sys,os,hashlib
def norm(o):
    if isinstance(o,dict): return {k:norm(v) for k,v in sorted(o.items())}
    if isinstance(o,list): return [norm(v) for v in o]
    return o
VOL={'runtime_entity_id','entity_id','current_tick','seed','level_id','world_name','server_identifier','correlation_id','multiplayer_correlation_id','player_position','rotation','spawn_position','day_cycle_stop_time','time','world_template_id','premium_world_template_id','scenario_identifier','owner_identifier'}
for f in sorted(set(os.listdir(sys.argv[1]))|set(os.listdir(sys.argv[2]))):
    pa,pb=os.path.join(sys.argv[1],f),os.path.join(sys.argv[2],f)
    if not(os.path.exists(pa) and os.path.exists(pb)): print(f,'FALTA en uno'); continue
    a=norm(json.load(open(pa))); b=norm(json.load(open(pb)))
    if a==b: print(f,'IGUAL',os.path.getsize(pa),'bytes'); continue
    dif=[k for k in set(a)|set(b) if a.get(k)!=b.get(k)] if isinstance(a,dict) else ['(lista)']
    serio=[k for k in dif if k not in VOL]
    print(f,'distinto en',dif,'-> SERIO' if serio else '-> solo campos que cambian en cada entrada')
    for k in serio[:4]:
        x,y=a.get(k),b.get(k)
        if isinstance(x,list) and isinstance(y,list): print('   ',k,len(x),len(y),'primer distinto:',next((i for i,(p,q) in enumerate(zip(x,y)) if p!=q),None))
        else: print('   ',k,str(x)[:120],'|',str(y)[:120])
