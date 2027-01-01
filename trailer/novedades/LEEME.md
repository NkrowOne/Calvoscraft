# Vídeos de las novedades

Planos para el mod de rodaje (`trailer/rodaje`), con el mundo de la 2.0 (los de `m_`, con el mod de la 2.1) y los personajes de `skins/`.

- `planos/*.json`: un archivo por toma. Las de 1080 × 1920 no llevan prefijo; las que empiezan por `w_` son las mismas, apaisadas, para 1920 × 1080.
- `skins/*.png`: van en el cliente, en `assets/rodaje/textures/skins/` del mod de rodaje. Cada actor usa la que lleva su nombre en minúsculas.
- Letra inicial: `j` juguetes, `f` La Pista, `g` Juegos del Calvo, `e` los esbirros, `h` noche de caza, `c` carrera de cerdos, `s` escudos, `r` ciudad, `m` instrumentos.

Orden del rodaje y qué mirar en cada toma:

1. `e_porton` y `e_entra` enseñan al mismo jefe. El orden de los jefes sale al azar: se repite `e_entra` hasta que coincida.
2. En las tomas `c_` hay una carrera entera por toma. Cada una espera a que acabe la anterior.
3. En las `h_` las criaturas persiguen a los personajes: si una tapa la cámara más de medio segundo, se repite.
4. Las `m_` necesitan el mod de la 2.1 y `SolistaMixin` en el mod de rodaje: sin él, los músicos se mueven acelerados.
