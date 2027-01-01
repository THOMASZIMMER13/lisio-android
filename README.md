# Lisio

[![Build Lisio](https://github.com/THOMASZIMMER13/lisio-android/actions/workflows/fork_apk.yml/badge.svg)](https://github.com/THOMASZIMMER13/lisio-android/actions/workflows/fork_apk.yml)
[![Dernière version](https://img.shields.io/github/v/release/THOMASZIMMER13/lisio-android?label=version)](https://github.com/THOMASZIMMER13/lisio-android/releases/latest)

Lisio est un client Android pour [Audiobookshelf](https://www.audiobookshelf.org/), pensé pour écouter ses livres audio **au lecteur d'écran** (TalkBack et autres), sans avoir besoin de regarder l'écran.

C'est un fork de [Lissen](https://github.com/GrakovNe/lissen-android), de [GrakovNe](https://github.com/GrakovNe), largement retravaillé pour l'accessibilité.

## Fonctionnalités

### Accessibilité
- Libellés, rôles et états sur chaque contrôle ; titres de section et d'écran pour naviguer vite.
- Retours vocaux pour tout ce qui se passe en arrière-plan : téléchargements, favoris, erreurs, fin de livre, session expirée, passage hors ligne.
- Actions TalkBack (menu d'actions, « rotor ») sur chaque livre : **Lecture / Pause** en premier, télécharger, favori, marquer comme terminé ou non terminé.
- Curseur de lecture calme, réglé sur le pas d'avance, et position annoncée à la minute.
- Widgets lisibles : chacun annonce ce qu'il fait (« Ouvrir le lecteur : titre du livre », « Lecture », « Pause »).
- Vérifications d'accessibilité automatiques (Accessibility Test Framework de Google) à chaque modification du code.

### Écoute
- Navigation par onglets (Accueil, Bibliothèque, Recherche, Téléchargements) avec mini-lecteur, qui affiche le chapitre en cours.
- Lecture directe depuis les listes, sans ouvrir le lecteur.
- Fin de livre : le tome suivant de la série est annoncé et proposé ; il ne démarre tout seul que si vous activez l'option.
- **Reprise au bon endroit** : après une pause de plus d'une minute, l'écran verrouillé, un casque ou un widget reprennent là où vous avez écouté en dernier, même sur un autre appareil.
- **Minuteur de sommeil** : par durée, par nombre de chapitres, ou automatique la nuit aux heures choisies.
- Début et fin de chaque chapitre sautés (à régler par livre), silences sautés : en option.
- Retour de quelques secondes à la pause (réglable), égaliseur, renforcement du volume, signets.
- Widgets d'écran d'accueil (lecteur, couverture, petite couverture 1 × 1 qui met en lecture ou en pause) et raccourci « Reprendre la lecture » sur l'icône.
- **Android Auto** : Récents (avec la progression de chaque livre), Nouveautés (les derniers livres ajoutés), bibliothèque par séries, auteurs, genres et étiquettes, téléchargements ; boutons vitesse et signet ; commande vocale (« Ok Google, écoute *titre* sur Lisio »).

### Bibliothèque et recherche
- Recherche locale rapide sur toute la bibliothèque : sans accents ni majuscules, mots dans n'importe quel ordre, tolérance aux fautes de frappe.
- Filtres : téléchargés, état de lecture (non commencés, en cours, terminés), recherche dans un seul champ (titre, auteur, série, narrateur).
- Regroupement par auteur et par série, téléchargement d'une série ou d'un auteur en une action.

### Connexion, hors ligne et téléchargements
- **Trouver mon serveur sur le Wi-Fi** : le premier bouton de l'écran de connexion (il est aussi dans le réglage de l'adresse locale) cherche Audiobookshelf sur le réseau local, aux ports habituels (13378, 80, 3333 et 30067), et remplit l'adresse. S'il ne trouve rien, il demande le port : seuls les chiffres sont à taper. Rien n'est envoyé hors du réseau, et rien avant d'avoir touché le bouton.
- **Adresse locale sans localisation** : au lancement et à chaque changement de réseau, Lisio essaie toutes les adresses connues du serveur en même temps et prend l'adresse locale si elle répond (plus rapide, et elle marche sans Internet). Le nom du Wi-Fi n'est jamais lu : aucune permission de localisation.
- **Adresse de secours** : si l'adresse utilisée ne répond plus, Lisio passe sur une autre adresse du même serveur.
- L'Accueil attend que la bonne adresse soit trouvée avant d'interroger le serveur, et se recharge tout seul quand le serveur répond de nouveau ; la Bibliothèque aussi.
- Accueil affiché instantanément depuis la dernière copie, puis mis à jour.
- Sans serveur : l'Accueil, la Bibliothèque et les livres passent sur les livres téléchargés en quelques secondes.
- Espace utilisé par les téléchargements, et suppression automatique des livres terminés (désactivée par défaut, après 24 heures ou 7 jours). Un téléchargement interrompu par une erreur est remis en ordre.
- Progression enregistrée hors ligne, renvoyée au serveur dès le retour du réseau.

### Maintenance
- **Mise à jour depuis l'app** : Réglages > Mise à jour, avec le numéro de la version installée et de celle proposée.
- **Quoi de neuf** : après chaque mise à jour, une fenêtre présente les nouveautés en français ; elle reste consultable dans Réglages > Mise à jour.
- Journal d'activité lisible dans l'app (Réglages > Avancé > Voir le journal), adresses de serveur et jetons masqués.
- Aucun rapport de plantage envoyé à l'extérieur.

## Installation

### Avec Obtainium (mises à jour automatiques, recommandé)

[![Get it on Obtainium](https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/THOMASZIMMER13/lisio-android)

1. Installez [Obtainium](https://github.com/ImranR98/Obtainium/releases).
2. Sur votre téléphone, ouvrez le lien du badge ci-dessus (ou, dans Obtainium, « Ajouter une application » avec l'adresse `https://github.com/THOMASZIMMER13/lisio-android`), puis installez.
3. Connectez-vous à votre serveur Audiobookshelf.

Obtainium suit les versions numérotées (`v1.1.66`, `v1.1.67`…) et prévient de chaque nouvelle version, sans aucun réglage particulier.

### À la main

1. Téléchargez `Lisio.apk` dans la [dernière version](https://github.com/THOMASZIMMER13/lisio-android/releases/latest).
2. Ouvrez-le sur votre téléphone et autorisez l'installation depuis cette source.
3. Connectez-vous à votre serveur Audiobookshelf.

Lisio s'installe **à côté** de Lissen (identifiant `org.grakovne.lissen.access.preview`) : les deux applications peuvent cohabiter.

Les versions suivantes s'installent ensuite depuis **Réglages > Mise à jour** : Lisio y propose chaque nouvelle version publiée par l'intégration continue de ce dépôt, une fois tous ses tests passés, y compris ceux sur émulateur. Chaque version est numérotée (1.1.66, 1.1.67…) et ses nouveautés sont décrites sur la [page des versions](https://github.com/THOMASZIMMER13/lisio-android/releases).

## Vérifier un APK

Les APK de Lisio sont signés avec ce certificat (empreinte SHA-256) :

```
51:AB:86:8E:4B:1B:BD:47:2F:A7:C6:D1:C3:69:9F:57:FB:9F:2A:8A:0E:4D:6B:DD:6C:BD:60:AA:8A:8C:0C:00
```

Vérification avec [apksigner](https://developer.android.com/tools/apksigner) :

```
apksigner verify --print-certs Lisio.apk
```

## Construire Lisio

```
git clone https://github.com/THOMASZIMMER13/lisio-android.git
cd lisio-android
./gradlew assemblePreview   # l'APK distribué (« Lisio »)
./gradlew assembleDebug     # version de développement
```

Le SDK Android doit être indiqué dans `local.properties`. Sans les clés de signature du dépôt, l'APK est signé avec une clé temporaire.

Chaque push lance les tests unitaires, Android Lint et les tests sur émulateur, dont les vérifications d'accessibilité. La version publiée est numérotée automatiquement (1.1.*numéro de build*), et ses notes viennent de `app/src/main/assets/whats_new.json`, le même fichier que la fenêtre « Quoi de neuf ».

## Crédits

Lisio repose sur [Lissen](https://github.com/GrakovNe/lissen-android), le lecteur Audiobookshelf de [Max Grakov (GrakovNe)](https://github.com/GrakovNe). Ses nouveautés et corrections sont reprises régulièrement, adaptées au travail d'accessibilité de Lisio.

## Licence

Lisio est distribué sous licence MIT, comme Lissen. Voir le fichier [LICENSE](LICENSE).
