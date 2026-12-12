# Lisio

[![Build Lisio](https://github.com/THOMASZIMMER13/lissen-android/actions/workflows/fork_apk.yml/badge.svg)](https://github.com/THOMASZIMMER13/lissen-android/actions/workflows/fork_apk.yml)
[![Dernière version](https://img.shields.io/github/v/release/THOMASZIMMER13/lissen-android?label=version)](https://github.com/THOMASZIMMER13/lissen-android/releases/latest)

Lisio est un client Android pour [Audiobookshelf](https://www.audiobookshelf.org/), pensé pour écouter ses livres audio **au lecteur d'écran** (TalkBack et autres), sans avoir besoin de regarder l'écran.

C'est un fork de [Lissen](https://github.com/GrakovNe/lissen-android), de [GrakovNe](https://github.com/GrakovNe), largement retravaillé pour l'accessibilité.

## Fonctionnalités

### Accessibilité
- Libellés, rôles et états sur chaque contrôle ; titres de section et d'écran pour naviguer vite.
- Retours vocaux pour tout ce qui se passe en arrière-plan : téléchargements, favoris, erreurs, fin de livre, session expirée, passage hors ligne.
- Actions TalkBack (menu d'actions, « rotor ») sur chaque livre : **Lecture / Pause** en premier, télécharger, favori, marquer comme terminé ou non terminé.
- Curseur de lecture calme, réglé sur le pas d'avance, et position annoncée à la minute.

### Écoute
- Navigation par onglets (Accueil, Bibliothèque, Recherche, Téléchargements) avec mini-lecteur, qui affiche le chapitre en cours.
- Lecture directe depuis les listes, sans ouvrir le lecteur.
- Fin de livre : le tome suivant de la série est annoncé et proposé, sans démarrer tout seul.
- Retour de quelques secondes à la pause (réglable), égaliseur, renforcement du volume, minuteur de sommeil.

### Bibliothèque et recherche
- Recherche locale rapide sur toute la bibliothèque : sans accents ni majuscules, mots dans n'importe quel ordre, tolérance aux fautes de frappe.
- Filtres : téléchargés, état de lecture (non commencés, en cours, terminés), recherche dans un seul champ (titre, auteur, série, narrateur).
- Regroupement par auteur et par série, téléchargement d'une série ou d'un auteur en une action.

### Hors ligne et téléchargements
- Accueil affiché instantanément depuis la dernière copie, puis mis à jour.
- Sans serveur : l'Accueil, la Bibliothèque et les livres passent sur les livres téléchargés en quelques secondes.
- Adresse de secours : si l'adresse du serveur ne répond pas, Lisio essaie les autres adresses connues du même serveur (par exemple l'adresse locale).
- Espace utilisé par les téléchargements, et suppression automatique des livres terminés (désactivée par défaut, après 24 heures ou 7 jours).
- Progression enregistrée hors ligne, renvoyée au serveur dès le retour du réseau.

### Maintenance
- **Mise à jour depuis l'app** : Réglages > Mise à jour.
- Journal d'activité lisible dans l'app (Réglages > Avancé > Voir le journal), adresses de serveur et jetons masqués.
- Aucun rapport de plantage envoyé à l'extérieur.

## Installation

1. Téléchargez `Lisio.apk` dans la [dernière version](https://github.com/THOMASZIMMER13/lissen-android/releases/latest).
2. Ouvrez-le sur votre téléphone et autorisez l'installation depuis cette source.
3. Connectez-vous à votre serveur Audiobookshelf.

Lisio s'installe **à côté** de Lissen (identifiant `org.grakovne.lissen.access.preview`) : les deux applications peuvent cohabiter.

Les versions suivantes s'installent ensuite depuis **Réglages > Mise à jour** : Lisio y propose chaque nouvelle version publiée par l'intégration continue de ce dépôt, une fois tous ses tests passés.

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
git clone https://github.com/THOMASZIMMER13/lissen-android.git
cd lissen-android
./gradlew assemblePreview   # l'APK distribué (« Lisio »)
./gradlew assembleDebug     # version de développement
```

Le SDK Android doit être indiqué dans `local.properties`. Sans les clés de signature du dépôt, l'APK est signé avec une clé temporaire.

Chaque push lance les tests unitaires, Android Lint et les tests instrumentés sur émulateur.

## Crédits

Lisio repose sur [Lissen](https://github.com/GrakovNe/lissen-android), le lecteur Audiobookshelf de [Max Grakov (GrakovNe)](https://github.com/GrakovNe). Les corrections du projet d'origine sont reprises régulièrement.

## Licence

Lisio est distribué sous licence MIT, comme Lissen. Voir le fichier [LICENSE](LICENSE).
