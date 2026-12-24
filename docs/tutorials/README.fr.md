# Guide d'utilisation de Zhaoxi v2.5.2

Zhaoxi est une application de planning et d'habitudes qui fonctionne d'abord hors ligne : une phrase devient des tâches planifiées, les habitudes vivent dans un calendrier, un widget 4×4 reste sur l'écran d'accueil et l'IA ne s'exécute que lorsque vous appuyez, avec votre propre API.

## 1. Installation et premier lancement

Téléchargez l'APK (environ 3.5 MB). Android 8.0 ou plus est requis. Ouvrez le fichier depuis le gestionnaire de fichiers et autorisez « Installer des applications inconnues ».

Au premier lancement, un contrôle des autorisations s'affiche. Il ne contient qu'une phrase d'exemple et ne précharge aucune tâche. Après « Entrer dans Zhaoxi », Aujourd'hui est vide et trois habitudes modifiables sont créées : Étude, Sport et Arrêter de fumer et boire.


## 2. Contrôle des autorisations : notifications, alarmes exactes, arrière-plan

Sur l'écran initial ou dans Moi → Contrôle des autorisations, vérifiez et activez chaque élément :

- Notifications : rappels de tâches, échéances de devoirs et rappel quotidien de pointage.
- Alarmes exactes : déclenche les rappels à l'heure ; sans elles, Android peut les retarder de 1 à 3 minutes.
- Arrière-plan : désactive l'optimisation de la batterie pour restaurer les rappels après un redémarrage.
Sur Xiaomi HyperOS / MIUI, autorisez aussi le démarrage automatique et désactivez l'économie de batterie. Sur HarmonyOS 2–4, autorisez l'activité en arrière-plan dans les réglages batterie/démarrage des applis.


## 3. Décomposition intelligente : une phrase en cartes

Appuyez sur le « + » central, saisissez un paragraphe comme « Je dois finir mes devoirs de maths avant demain ; il y a une réunion ce samedi ; dimanche je dois prévenir quelqu'un de cette tâche », puis « Lancer l'analyse ».

Quatre filtres hors ligne s'enchaînent : temps (demain / ce samedi / dimanche / dans deux semaines / fin du mois / 15 h), personne (prévenir quelqu'un / en parler au tuteur), type (réunion / devoirs / tâche) et rappel (réunion 30 min avant, devoirs 60 min, tâches 30 min ; journée entière à 09:00).

Chaque carte affiche l'expression reconnue, la date, l'heure, la personne, le type et la confiance. « Ajuster » permet de modifier titre, type, date, heure, personne et notes. « Tout envoyer » les ajoute au calendrier : retour à Aujourd'hui s'il y a des tâches du jour, sinon le calendrier saute à la date concernée.

Les tâches sans heure sont placées aujourd'hui. « Avant / d'ici » est traité comme une échéance (23:59 par défaut).


## 4. Calendrier d'habitudes et widget 4×4

Appuyez sur l'icône cible en haut à droite d'Aujourd'hui ou ouvrez Moi → Calendrier d'habitudes. Changez d'habitude avec les onglets ; « + » crée une habitude personnalisée avec icône et couleur.

Touchez une date dans le mois puis « Pointer » en bas pour l'activer ou l'annuler. Aujourd'hui et le passé sont autorisés, le futur est bloqué. La série est recalculée instantanément.

Ajouter le widget : dans la page « Widget » de l'app, appuyez sur « Ajouter à l'écran d'accueil ». La boîte système affiche un aperçu 4×4 ; confirmez. Si votre lanceur ne permet pas l'ajout en un geste, appuyez longuement sur un espace vide → Widgets (ou Widgets de bureau / Widgets de fenêtre sur HarmonyOS) → cherchez « Zhaoxi » → faites glisser.

Dans le widget : un onglet change d'habitude, toucher une date pointe ou annule directement, le bouton du bas pointe la date sélectionnée (aujourd'hui par défaut), « › » ou le mois ouvre le calendrier d'habitudes de l'app.

Compatibilité : Android 8.0+ (ajout 4×4, changement d'onglet, pointage par date et synchronisation testés sur Android 16 avec Pixel Launcher). Xiaomi HyperOS / MIUI et HarmonyOS 2–4 utilisent le même AppWidget standard et devraient fonctionner, sans test sur appareil réel. HarmonyOS NEXT (5.x) n'exécute plus les APK et exige un HAP natif distinct.


## 5. Agent IA : apportez votre propre modèle

Dans Moi → AI Agent, saisissez une Base URL (par exemple https://api.openai.com/v1 ou tout point de terminaison compatible OpenAI Chat Completions), une clé API et un nom de modèle. Appuyez sur « Tester la connexion » puis « Enregistrer ».

Ouvrez une tâche → détails → choisissez « Décomposition détaillée », « Aide aux devoirs » ou « Concevoir un plan » dans la carte AI Assistant. Le résultat suit ce mode : étapes et timing, explication et résolution guidée, ou jalons et plans de risque.

Confidentialité : uniquement sur appui, l'app envoie le titre, le type, l'heure, la personne, les notes et la phrase d'origine de la tâche en cours. La clé API reste sur l'appareil, n'est jamais incluse dans les exports et ne transite par aucun serveur tiers. Seul https est autorisé ; pour le débogage local, http://10.0.2.2, http://localhost et http://127.0.0.1 sont acceptés.


## 6. Badges, export et réinitialisation

Moi → Badges débloque définitivement 12 badges selon votre plus longue série : Début 1 / 3 / 7 jours ; Habitude 15 / 30 / 60 jours ; Long terme 100 / 180 / 365 jours ; Toute une vie 3 / 5 / 10 ans.

Moi → Exporter les données en un geste écrit une sauvegarde JSON dans Download/朝夕备份 (dossier 朝夕备份) : tâches, pointages, habitudes, pseudo et préférences de rappel quotidien, sans la clé API.

Effacer toutes les données supprime tâches, pointages, habitudes, pseudo, rappels et configuration IA, et restaure les trois habitudes initiales. Action irréversible : exportez d'abord.


## 7. Raccourcis par appui long sur l'icône

Un appui long sur l'icône affiche quatre raccourcis : Décomposition intelligente, Pointage du jour, Ouvrir le calendrier d'habitudes et Voir rythme et badges.

« Pointage du jour » valide immédiatement le pointage avec des confettis ; « Décomposition intelligente » ouvre directement la saisie.



## 8. FAQ

- Widget introuvable ? Utilisez « Ajouter à l'écran d'accueil » dans la page Widget. Certains lanceurs regroupent les widgets sous Widgets de bureau / Widgets de service / Widgets de fenêtre ; chercher « Zhaoxi » est plus rapide. HarmonyOS NEXT ne prend pas en charge les APK.
- Rappels en retard ? Activez notifications, alarmes exactes et arrière-plan ; sur Xiaomi/Huawei autorisez le démarrage automatique et désactivez l'économie de batterie.
- L'IA échoue ? Vérifiez que la Base URL commence par https:// (ou est une adresse locale de débogage), que la clé et le modèle sont corrects et que le réseau fonctionne.
- Où sont mes données ? Uniquement dans le stockage privé de l'appareil. La désinstallation les efface : exportez d'abord.
- D'anciennes tâches de démo restent après une réinstallation ? La version stable ne supprime pas les anciennes données locales ; exécutez une fois « Effacer toutes les données » dans Moi.
- Version iOS ? Cette livraison est un APK Android uniquement ; iOS nécessiterait une app native en Swift.
