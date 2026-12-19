# Narutsaka Tensura Skills

Addon Minecraft 1.21.1 NeoForge + Tensura: Reincarnated 2.0.1.5 + ManasCore 4.0.0.2
(modpack Tensura Neo Otherworld 1.1.3d). API verificada con javap sobre los jars reales:
Skill(SkillType.UNIQUE), SkillAPI.getSkillRegistry(), RaceAPI.getRaceRegistry(),
TensuraRace, getMagiculeCost y EnergyHelper.drainEnergy.

## Instalar
1. Jar en la carpeta mods del modpack (cliente y servidor).
2. Ítems en creativo con nombre exacto de cada skill (Neren, Nishio, Honekushi, Sura,
   Nikola, Francisco, Tsuki, Uraume, Iraklís, Michael, Math, Kurt, Tanaka, Nuke, Ness,
   Aki, James, Masachika, Bin): click derecho y aprendes la skill.
3. Raza Kuro en el selector de raza del mod.

## Compilar
JDK 21, jars tensura.jar y manascore.jar en libs/, ./gradlew build. Jar en build/libs/.

## Aproximaciones documentadas
Neren almacén 540 abre página de 54 (resto guardado); Nikola comandos por chat
!tp/!summon/!give sin GUI; Math suma por chat !math; Aki FOV con zoom mod;
Michael drops vanilla equivalentes; Kuro reputación -5 y brazos extra sin visual;
estado en memoria se pierde al reiniciar servidor.

## Sin verificar
Arranque en modpack completo en el PC de Izan.
