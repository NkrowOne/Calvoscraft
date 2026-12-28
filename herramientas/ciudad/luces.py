"""Alumbrado nocturno: bloques de luz invisibles sobre las calles y pegados a las fachadas y al rótulo.

Se ejecuta dentro de ciudad.py, con todo ya construido. Las parcelas quedan fuera: cada uno ilumina la suya.
"""
lleno = W != 0
a_cielo = np.flip(np.cumsum(np.flip(lleno, 1), 1), 1) == 0  # nada encima
en_parcela = np.zeros((2 * R, 2 * R), bool)
for _, x0, z0, lado, _ in RECINTOS:
    en_parcela[x0 + R - 1:x0 + R + lado + 1, z0 + R - 1:z0 + R + lado + 1] = True
ax, ay, az = np.arange(2 * R) - R, np.arange(ALTO) + Y0, np.arange(2 * R) - R

verdes = np.array(["leaves" in b or "grass" in b or "vine" in b or "flower" in b or "lantern" in b for b in L.paleta])
obra = lleno & ~verdes[W]
junto = np.zeros_like(obra)
for d in (1, 2):
    junto[d:] |= obra[:-d]
    junto[:-d] |= obra[d:]
    junto[:, :, d:] |= obra[:, :, :-d]
    junto[:, :, :-d] |= obra[:, :, d:]
dentro_muro = (RAD < BORDE)[:, None, :] & ~en_parcela[:, None, :]
altura = ay[None, :, None] - np.round(SUELO).astype(int)[:, None, :]
fachada = junto & a_cielo & dentro_muro & (altura >= 7)
fachada &= ((ax[:, None, None] + 2 * az[None, None, :]) % 7 == 0) & (ay[None, :, None] % 6 == 1)
calle = ~lleno & a_cielo & dentro_muro & (altura == 5)
calle &= (ax[:, None, None] % 9 == 0) & (az[None, None, :] % 9 == 0)
# Habitaciones encendidas y apagadas detrás de los cristales: de día no se nota y de noche dan vida.
cristal = np.array(["stained_glass" in b and "pane" not in b for b in L.paleta])[W]
tras_cristal = np.zeros_like(obra)
for d in (1, 2):
    tras_cristal[d:] |= cristal[:-d]
    tras_cristal[:-d] |= cristal[d:]
    tras_cristal[:, :, d:] |= cristal[:, :, :-d]
    tras_cristal[:, :, :-d] |= cristal[:, :, d:]
hab = (ax[:, None, None] // 6 * 73856093) ^ (ay[None, :, None] // 5 * 19349663) ^ (az[None, None, :] // 6 * 83492791)
cuarto = tras_cristal & ~lleno & ~a_cielo & dentro_muro & (altura >= 1) & (np.abs(hab) % 10 < 6)
cuarto &= (ax[:, None, None] + az[None, None, :]) % 3 == 0
W[cuarto] = L.id("light[level=15]")
W[fachada] = L.id("light[level=14]")
W[calle] = L.id("light[level=13]")
print("luces", int(fachada.sum()), "en fachadas,", int(calle.sum()), "en calles,", int(cuarto.sum()), "en habitaciones")
