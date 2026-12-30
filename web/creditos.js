'use strict';
// Los mods de mods/mods.lock.json y sus autores: [página en Modrinth, nombre, autores, licencia, dirección de la licencia].
// Algunas licencias, como la de los mapas de Xaero, obligan a nombrar al autor y a enlazar su página. Una prueba avisa si falta un mod.
const MODPACK = [
  ['appleskin', 'AppleSkin', 'squeek502', 'Unlicense', 'https://spdx.org/licenses/Unlicense.html'],
  ['cloth-config', 'Cloth Config API', 'shedaniel', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['configured-defaults', 'Configured Defaults', 'Fuzs', 'MPL-2.0', 'https://spdx.org/licenses/MPL-2.0.html'],
  ['emotecraft', 'Emotecraft', 'KosmX y dima_dencep', 'GPL-3.0', 'https://spdx.org/licenses/GPL-3.0-or-later.html'],
  ['entityculling', 'Entity Culling', 'tr7zw', 'tr7zw Protective License', 'https://github.com/tr7zw/EntityCulling/blob/1.18/LICENSE-EntityCulling'],
  ['fabric-api', 'Fabric API', 'FabricMC', 'Apache-2.0', 'https://spdx.org/licenses/Apache-2.0.html'],
  ['ferrite-core', 'FerriteCore', 'malte0811', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['iris', 'Iris Shaders', 'coderbot e IMS212', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['jade', 'Jade', 'Snownee', 'CC-BY-NC-SA-4.0', 'https://creativecommons.org/licenses/by-nc-sa/4.0/'],
  ['jei', 'Just Enough Items', 'mezz', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['lambdynamiclights', 'LambDynamicLights', 'LambdAurora', 'Lambda License', 'https://github.com/LambdAurora/LambDynamicLights/blob/HEAD/LICENSE'],
  ['litematica', 'Litematica', 'masa y sakura-ryoko', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['lithium', 'Lithium', 'JellySquid y 2No2Name', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['malilib', 'MaLiLib', 'masa y sakura-ryoko', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['mezzconfig', 'MezzConfig', 'mezz', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['modmenu', 'Mod Menu', 'Prospector y TerraformersMC', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['mouse-tweaks', 'Mouse Tweaks', 'YaLTeR', 'BSD-3-Clause', 'https://spdx.org/licenses/BSD-3-Clause.html'],
  ['not-enough-animations', 'Not Enough Animations', 'tr7zw', 'tr7zw Protective License', 'https://github.com/tr7zw/NotEnoughAnimations/blob/main/LICENSE'],
  ['player-animation-library', 'Player Animation Library', 'ZigyTheBird y dima_dencep', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['simple-voice-chat', 'Simple Voice Chat', 'Max Henkel', 'Todos los derechos reservados', ''],
  ['sodium', 'Sodium', 'JellySquid y CaffeineMC', 'PolyForm Shield 1.0.0', 'https://github.com/CaffeineMC/sodium/blob/dev/LICENSE.md'],
  ['placeholder-api', 'Text Placeholder API', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['xaeros-minimap', 'Xaero\'s Minimap', 'xaero96', 'Todos los derechos reservados', ''],
  ['xaeros-world-map', 'Xaero\'s World Map', 'xaero96', 'Todos los derechos reservados', ''],
];
const SERVIDOR = [
  ['brewery', 'Patbox’s Brewery', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['farmers-delight-polymer', 'Polymer Patch for Farmer’s Delight', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['farmers-delight-refabricated', 'Farmer’s Delight Refabricated', 'vectorwing, Cassian, MehVahdJukaar y ProbablyEkho', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['polychess', 'PolyChess', 'Sun_Phoen1x', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['audioplayer', 'AudioPlayer', 'Max Henkel', 'Todos los derechos reservados', ''],
  ['chunky', 'Chunky', 'pop4959', 'GPL-3.0', 'https://spdx.org/licenses/GPL-3.0-only.html'],
  ['cristel-lib', 'Cristel Lib', 'Cristelknight', 'CC-BY-NC-ND-4.0', 'https://creativecommons.org/licenses/by-nc-nd/4.0/'],
  ['dungeons-and-taverns', 'Dungeons and Taverns', 'NovaWostra', 'Todos los derechos reservados', ''],
  ['easyauth', 'EasyAuth', 'NikitaCartes', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['explorify', 'Explorify', 'bebebea_loste', 'Todos los derechos reservados', ''],
  ['fabric-language-kotlin', 'Fabric Language Kotlin', 'FabricMC', 'Apache-2.0', 'https://spdx.org/licenses/Apache-2.0.html'],
  ['fallingtree', 'FallingTree', 'Rakambda', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['filament', 'filament', 'tomalbrc', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-or-later.html'],
  ['floodgate', 'Floodgate', 'GeyserMC', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['geyser', 'Geyser', 'GeyserMC', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['ledger', 'Ledger', 'Potatoboy9999 y DrexHD', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['lithostitched', 'Lithostitched', 'Apollo', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['luckperms', 'LuckPerms', 'lucko', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['mns-moogs-nether-structures', 'Moog\'s Nether Structures', 'FinnDog_123', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['moogs-structure-lib', 'Moog\'s Structure Lib', 'FinnDog_123', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['nullscape', 'Nullscape', 'Stardust Labs', 'Stardust Labs License', 'https://github.com/Stardust-Labs-MC/license/blob/main/license.txt'],
  ['otterlib', 'OtterLib', 'Oth3r', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['polydecorations', 'PolyDecorations', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['polydex', 'Polydex', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['polymer', 'Polymer', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['roguelikedungeons', 'Roguelike Dungeons', 'Greymerk', 'GPL-3.0', 'https://spdx.org/licenses/GPL-3.0-only.html'],
  ['sit', 'Sit!', 'Oth3r', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['skinrestorer', 'Skin Restorer', 'Lionarius', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['solstice-essentials', 'Solstice Essentials', 'AlexDevs', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['spark', 'spark', 'lucko', 'GPL-3.0', 'https://spdx.org/licenses/GPL-3.0-only.html'],
  ['structory', 'Structory', 'Stardust Labs', 'Stardust Labs License', 'https://github.com/Stardust-Labs-MC/license/blob/main/license.txt'],
  ['terralith', 'Terralith', 'Stardust Labs', 'Stardust Labs License', 'https://github.com/Stardust-Labs-MC/license/blob/main/license.txt'],
  ['tsa-decorations', 'Tom\'s Server Additions: Decorations & Furniture', 'tomalbrc', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['towns-and-towers', 'Towns and Towers', 'Biban_Auriu, Kubek y Cristelknight', 'CC-BY-NC-SA-4.0', 'https://creativecommons.org/licenses/by-nc-sa/4.0/'],
  ['universal-graves', 'Universal Graves', 'Patbox', 'LGPL-3.0', 'https://spdx.org/licenses/LGPL-3.0-only.html'],
  ['vanish', 'Vanish', 'DrexHD', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['worldedit', 'WorldEdit', 'EngineHub', 'GPL-3.0', 'https://spdx.org/licenses/GPL-3.0-only.html'],
];
const OTROS = [
  ['mod/mob-heads', 'Jodek\'s Mob Heads', 'Jodek', 'MIT', 'https://spdx.org/licenses/MIT.html'],
  ['shader/bsl-shaders', 'BSL Shaders', 'CaptTatsu', 'Todos los derechos reservados', ''],
];

const escapar = (t) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');
const lista = (mods) => mods.map(([pagina, nombre, autores, licencia, texto]) => {
  const url = 'https://modrinth.com/' + (pagina.includes('/') ? pagina : 'mod/' + pagina);
  return `<li><a href="${url}">${escapar(nombre)}</a><span>${escapar(autores)}</span><small>${texto ? `<a href="${escapar(texto)}">${escapar(licencia)}</a>` : escapar(licencia)}</small></li>`;
}).join('\n');

module.exports = { MODPACK, SERVIDOR, OTROS, lista };
