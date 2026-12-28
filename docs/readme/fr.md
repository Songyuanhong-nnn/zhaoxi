# 朝夕 Zhaoxi

<div align="center">

<img src="../assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**Une phrase devient un planning, on se concentre comme dans un petit village, chaque journée devient votre œuvre.**  
App de planning, d’habitudes et de concentration local-first : Android natif + PWA web multiplateforme + bureau Windows.

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**Langues / Languages:**
[简体中文](../../README.md) · [English](../../README.en.md) · [日本語](../../README.ja.md) · [한국어](../../README.ko.md) · [Deutsch](de.md) · **Français** · [Español](es.md) · [Русский](ru.md)

[Télécharger l’APK](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [Ouvrir la version web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [Site](https://songyuanhong-nnn.github.io/zhaoxi/) · [Journal des modifications](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md)

</div>

---

## Qu’est-ce que c’est

Zhaoxi est une application de planning et de concentration **local-first**. Une phrase suffit : quatre portes déterministes la transforment en devoir / examen / réunion / tâche avec date et heure. Aujourd’hui, Calendrier, Concentration et Moi sont liés ; les données restent sur l’appareil — sans inscription, même hors ligne.

- **Saisie en une phrase**: portes temps, cible, type et rappel ; langage parlé, dates relatives, plages horaires, échéances
- **Aujourd’hui & Calendrier**: agenda du jour, bande hebdomadaire, calendrier mensuel, planification intelligente, comptes séparés
- **Habitudes & widget**: calendrier d’habitudes + widget 4×4 à pointer sans ouvrir l’app
- **Concentration · Village pixel**: minuteur d’atelier pour gagner des pièces ; 8 habitants génératifs avec horaires, mémoire et dialogues
- **Emploi du temps & examens**: OCR hors ligne intégré pour grilles d’emploi du temps et convocations
- **Outils**: vocabulaire anglais, actus anglaises du jour, calculatrice matricielle, traduction à l’écran, journal
- **Contrôle à distance & transfert**: pavé tactile distant et échange photo / vidéo / document sur le même Wi-Fi, hotspot ou Bluetooth
- **IA & MCP en option**: branchez votre modèle compatible OpenAI, ou laissez l’assistant du téléphone lire/écrire via MCP

## Fonctions principales

| Module | Ce qu’il fait |
|---|---|
| Analyse intelligente | Quatre portes (temps / cible / type / rappel) : langage parlé, dates relatives, plages, échéances |
| Aujourd’hui & Calendrier | Agenda trié par urgence, bande hebdo, vue mensuelle, planification, comptes |
| Habitudes & widget | Étiquettes et calendrier d’habitudes ; widget 4×4 à colonnes et confirmation |
| Concentration · Village | Minuteur d’atelier pour des pièces ; 8 habitants avec mémoire, horaires, chat, affinité ; concentration partagée |
| Emploi du temps & examens | OCR hors ligne pour grilles et convocations ; cours et examens apparaissent dans Calendrier et Aujourd’hui |
| Outils | Contrôle du téléphone & transfert, vocabulaire, actus, matrice, traduction, journal |
| Transfert de fichiers | Canal dédié (TCP 47812 / Bluetooth), jusqu’à 2 Go, SHA-256, bidirectionnel |
| Mise à jour & sauvegarde | Vérification et installation GitHub Release dans l’app ; export / import JSON |

## Nouveautés de la v2.14.0

- **Village pixel partagé Android · Web · PC** : hébergez ou rejoignez un monde LAN (téléphone, navigateur ou PC Windows peuvent héberger) ou une salle cloud. Chacun pilote son propre PNJ sur une carte 1280×820 avec 12 parcelles détaillées, 58 points d'interaction, PNJ anniversaire et dates de fêtes exactes. Sur le Web, cliquez sur « 进入共享世界 ».
- **Vérification réelle du Star GitHub** : consultation publique de la liste des étoiles (sans récompense) et vérification personnelle par jeton temporaire (jamais enregistré), avec déduplication serveur par ID GitHub et compte avant d'accorder +20 pièces.
- **Concentration et interface** : 12 bruits blancs à mixer avec minuteur, 2048 animé (glissement, fusion, apparition), variantes Schulte et classements, page Aujourd'hui réorganisée, assistant intégré aux détails, à la carte, au carnet de comptes et à la saisie, initialisation vierge sans exemple pour les nouveaux comptes, tâches passées archivées et transitions animées partout.
- **Guide Amap pour débutants** : 5 étapes illustrées pour obtenir une clé Web Service avec test réel et explication des codes d'erreur.

## Nouveautés de la v2.14.0

- **Aujourd'hui et Calendrier simplifiés** : météo + objectif réunis dans une carte principale (coussin expliqué) ; deux cartes seulement dans l'agenda (processus proche / tâche proche, anniversaires en tête, terminés masqués, une seule dépliée) ; santé, anglais et dîner réunis dans un bloc repliable ; actualités selon la spécialité ; calendrier réduit à « Calendrier | Comptes », historique et synchro en haut à droite.
- **Titres nominaux & quotas IA (clé côté serveur)** : titres locaux épurés ; découpage Agnes IA **2×/jour gratuits par utilisateur** (découpage local illimité gratuit) et vérification IA des OCR de photos peu sûrs (<85 %) **4×/mois gratuits** (texte masqué uniquement, remboursement automatique en cas d'échec). Crédits supplémentaires par **code d'invitation** ou **pack de crédits** (anti-doublon).
- **Conflits, rappels avancés et passerelle IA** : doublons/chevauchements confirmés (garder/remplacer/supprimer), rappels 10 min, 30 min, 1 h, 1 jour avant ; partage, traitement de texte sélectionné, presse-papiers et prompt d'export mémoire IA.
- **MatrixReducer externe et double mode focus** : installation directe depuis les Releases de MatrixReducer (SHA-256) ; bascule entre Focus Classique minimal (réglages repliés) et Mode Ville (démarrage en un clic) ; bruits blancs décochés coupés sans crash ; photos souvenirs vers le Hall des souvenirs, avatar photo et pseudo modifiable, transition des réglages fluide. **267** tests JUnit passent.

## Téléchargement & utilisation

### Téléchargement

| Plateforme | Comment | Remarque |
|---|---|---|
| Android | [`zhaoxi-v2.14.0.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ~18.9 Mo, OCR hors ligne inclus |
| Windows | `zhaoxi-pc-v2.14.0.exe` (Releases) | Double-clic : ouvre la même app web dans une fenêtre Edge / Chrome |
| iPhone / iPad | Ouvrir l’[app web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) → Partager → Sur l’écran d’accueil | PWA, hors ligne ; coque native via le paquet source iOS signé dans Xcode |
| Tout OS | Ouvrir l’[app web](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) dans un navigateur | PWA multiplateforme ; partage la salle de concentration Wi-Fi avec Android |

### Démarrer en trois étapes

1. Installer et ouvrir ; terminer le contrôle des permissions (notifications / alarmes exactes / arrière-plan, possible plus tard)
2. Toucher le « ＋ » orange en bas, saisir une phrase, vérifier le résultat et l’ajouter au planning
3. Dans « Moi → Outils », ouvrir calendrier d’habitudes, widget, vocabulaire, contrôle à distance et transfert

## Captures d’écran

| Aujourd’hui | Moi · Outils | Concentration |
|---|---|---|
| <img src="../assets/img/shot-today.jpg" width="240" /> | <img src="../assets/img/shot-me.jpg" width="240" /> | <img src="../assets/img/shot-focus.jpg" width="240" /> |

## Compléments

- **Données & confidentialité**: Tout reste sur l’appareil par défaut. L’IA et MCP sont facultatifs ; une sauvegarde JSON permet de changer d’appareil.
- **Limites des plateformes**: La concentration forcée du web dépend du bac à sable du navigateur (les changements d’onglet sont journalisés). iOS : PWA ou source auto-signée. HarmonyOS NEXT n’installe pas les APK Android.
- **Compilation**: `gradle :app:testDebugUnitTest` exécute 267 tests unitaires ; `gradle :app:assembleRelease` construit l’APK. App web dans `webapp/` (Node 18+, `node webapp/server.mjs` ouvre une salle LAN).
- **Pile technique**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose ; minSdk 26, targetSdk 35.
- **Journal**: Détails par version dans [CHANGELOG.md](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md). Version actuelle : v2.14.0.

---

Auteur : Banana · [GitHub](https://github.com/Songyuanhong-nnn)
