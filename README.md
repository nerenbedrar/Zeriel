# Narutsaka Tensura Skills

Addon Minecraft 1.21.1 NeoForge + Tensura: Reincarnated 2.0.1.5 + ManasCore 4.0.0.2
(modpack Tensura Neo Otherworld 1.1.3d). API verificada sobre los jars reales:
Skill(SkillType.UNIQUE/ULTIMATE), SkillAPI.getSkillRegistry(), RaceAPI.getRaceRegistry(),
TensuraRace, EvolutionRequirement, getMagiculeCost y EnergyHelper.

## Instalar
1. Jar en la carpeta mods del modpack (cliente y servidor), sustituyendo la version anterior.
2. Pestana de creativo "Narutsaka Tensura": item por skill, click derecho y la aprendes.
   La Ultimate Kuro no tiene item a proposito (solo evolucionando a Blattodea con
   Chosen One activado).
3. Razas base en el selector: Kuro, Orochi y Arana. El resto son evoluciones.

## 1.6.13
- Comandos toggle: `/toggleskill all` activa todas tus skills con toggle, `/toggleskill <skill>` activa una sola y `/toggleskill defensas` toggelea solo anulaciones y resistencias.
- Silencio total al matar aranas, siendo Kuro y no siendo Kuro: eliminados los dos mensajes de chat del contador de evolucion Kuro (aranas a punos). Sin texto sustituto ni actionbar. El contador `narutsaka_spider_fists` y toda la logica de evolucion quedan exactamente igual.

## Contenido 1.5.0 (fusion Soul Commander + Narutsaka Tensura)
- Soul Commander de Santiago integrado como la Unique "santiago" (antes vacia),
  un solo mod/jar para el mismo modpack. 6 modos: Possess (como Possession del
  modpack: rango 5, <10% vida, <25% de tu EP, resistencia espiritual endurece;
  coexistir indetectable, reactivar o /soulcommander detach), Rewrite (Sleep
  Mode real 60s), Takeover (solo dormido, control + iman de spiritrones),
  Suggestion pasivo/agresivo, Purifying Touch (10s, cooldown 60s; si el golpe
  fisico conecta purifica al Majin, absorbes skills y aura; >40000 EP alas/
  cuernos/halo permanentes cosmeticos) y Convert (unica via aura<->magicules
  1:1, agachado invierte; nunca automatica poseyendo, correccion v0.2).
  Costes de Santiago: adquisicion 100000; 1000/5000/5000/500/10000/0.
- Aproximaciones Soul Commander: camara anclada por teletransporte sobre el
  huesped, sin intercambio de stats/skills del huesped, Suggestion re-apunta
  al mas cercano, iman solo drena debiles, Majin purificado sin drops, alas
  cosmeticas (particulas + marca persistente, sin modelo).
- Contenido anterior 1.4.1:
- Notas del espacio 18, 19, 21, 22, 23 y 24: Kuro evoluciona a Cucaracha
  matando 15 aranas o aranas de cueva a punos (antes Giant Ants, seguia sin
  contar; progreso antiguo conservado); Aki metralleta cooldown 1s y
  sniper 3s, y setCoolDown ahora va en SEGUNDOS como en Tensura (antes se
  pasaban ticks y el sniper marcaba 30s+); Ari cooldown 0,5s, lista exacta
  de insectos (sin gigantes ni bulbos: "ant" casaba con giant/plant) y
  quita 2% de VIDA MAXIMA de verdad con modificador de atributo que se
  retira al morir el insecto; Math Set3 cooldown 0,1s con desbloqueo de
  50s tras el ejercicio, te dice que skills usaras y no copia resistencias
  ni anulaciones; Ace suelo de aceite sin agua, zona de particulas oscuras
  30s que con fuego de cualquier tipo crea muchos fuegos negros.
- Contenido anterior 1.4.0:
- Notas del espacio 10-17: cooldowns cortos y visibles donde la skill
  (setCoolDown(ticks, modo); antes iba al reves y no se veia), sin efecto =
  cooldown 1s con reembolso; Ari crear insectos 1s e insectos de mods
  (Tensura por ID); Aki balas minibloque de hierro; Math Set3 usa las 5
  copiadas a la vez desde el slot de Math sin aprenderlas (Set2 desbloquea);
  Masachika varios controlados, no se pegan entre ellos, kills +10% EP,
  jefe solo si EP <= 1,5x el tuyo; Ace aceite prende con mechero y Black
  Flame; Giant Ants a punos cuenta tambien por ultimo golpe a punos (10s) y
  el requisito ensena progreso; pestaña de creativo sin duplicados por pasada.
- Contenido anterior 1.3.0:
- 19 Unique originales con efectos.
- 12 Unique VACIAS (sin efectos todavia): Gremmi, Hiori, Juhgram, Kuni, Miki,
  Murasakibara, Natsuki, Roger, Shade, Sugaru, Wolfgang, Zack.
- 3 Ultimate VACIAS: Izan, Kumoko, Orochi.
- Notas del espacio: Ace, Ari, Drew, Grate (Unique con efectos) y Ultimate Kuro.
- Todas las Unique van al pool de reencarnacion/elegir raza/libro de uniques;
  las Ultimate no. Adquisicion 5000 magiculas, uso maximo 800 por modo.
- Kuro -> Cucaracha (50000 EP + 15 aranas/aranas de cueva a punos) -> Blattodea (200000 EP +
  matar a Rimuru + ancient city) -> Cucaracha Divina (3M EP, Rey Demonio, nombre,
  netherite completo, 2 Daemon Essence, matar al Warden).
- Orochi vacia: se parte en Dragon y Rey Demonio, ambas a Rey Dragon Demoniaco
  y de ahi a Gran Rey Demonio Draconico. Arana vacia: Ookamigumo -> Reina Arana.

## Compilar
JDK 21, jars tensura.jar y manascore.jar en libs/, ./gradlew build. Jar en build/libs/.
En GitHub Actions (repo nerenbedrar/Zeriel) ci_preparar.py descarga libs y genera
las texturas procedurales; el jar y el log se publican en la rama jar-compilado.

## Aproximaciones documentadas
Neren almacen 540 abre pagina de 54 (resto guardado); Nikola y Math por chat/comando;
reputacion de razas (-5/-18/-100/+300) sin contador unico en Tensura: se aproxima con
neutrales hostiles (Cucaracha/Blattodea) y Heroe de la Aldea permanente (Divina);
ancient city aproximada por bioma Deep Dark; aceite de Ace es zona de particulas sin agua que crea fuegos negros (fuego + humo negro, sin bloque de fuego negro en Tensura); dano espiritual de
radioactividad como dano magico; insectos de Ari domesticados por comportamiento
(no todos son TamableAnimal); crecimiento 1000x de Drew por muestreo + bone meal
repetido; estado en memoria (cola Drew, insectos, aceite, pacificados) se pierde
al reiniciar servidor; contadores de evolucion persisten en el jugador y cuentan
desde esta version.

## Sin verificar
Arranque y jugabilidad en el modpack completo en el PC de Izan. Compilar no prueba
que los efectos funcionen en juego.

- 1.6.11: skills vacias fuera de obtencion natural (solo comandos u objeto).
- 1.6.12: Soul Commander: poseer/TakeOver ya no hereda EP ni aura/magiculas (solo stats del cuerpo, vida, vida espiritual y skills); aura con cap duro al 100% en iman de espiritrones, Convert y Purifying Touch, con clamp cada segundo; resistencias solo si la criatura las tiene de verdad (mastery > 0), un salmon no da ninguna.
- 1.6.12 (extra): TakeOver exige ademas EP total de la criatura por debajo del 50% del EP total del usuario (dormida con Rewrite no basta). El aura de muerte es el iman de espiritrones robando aura/magiculas (no dano Holy; Holy solo repite ataques acertados en forma angelica): nuevo modo 7 Iman de Espiritrones para activarlo/desactivarlo, activado por defecto.
- 1.6.12 (extra 2): Purifying Touch solo concede skills Unique si Soul Commander esta en Mastery (isMastered); sin Mastery se saltan con mensaje EN/ES. Resto de tipos sin cambio.
- 1.6.12 (extra 3): Purifying Touch solo absorbe si EP criatura <=75% EP total usuario; si no, dano espiritual masivo sin absorber. Kuni con efectos y en pool natural: Virus Corrosivo (bloques 5x5x5), Virus Venenoso (Veneno II) y Virus Letal (-540 magiculas maximas/s hasta 0 y muere). Razas Orochi/Ookamigumo fuera de random (eleccion/evolucion/comando si). Alas angelicas mucho mas grandes, simetricas en espalda, textura detallada y brillo fullbright. Alcmion: alas negras + manzana dorada + cuernos de ciervo visibles con la skill. Soul Commander en Mastery: al morir te vuelves alma salvo dano espiritual. Convert da Mastery.
