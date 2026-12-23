# Brouillard

Application Android simple style "brouillard de guerre" / fog of war.

Les zones que tu parcours s'affichent progressivement sur un fond noir.

## Fonctionnalités (v1)

- Fond noir
- Enregistrement GPS uniquement quand l'application est ouverte
- Découpage en cases d'environ 20 mètres
- Sauvegarde des zones visitées
- Boutons Démarrer / Arrêter + Zoom + Effacer

## Comment compiler l'APK (depuis ton téléphone)

1. Crée un **nouveau dépôt** sur GitHub (ex: `Brouillard`)
2. Upload tous les fichiers de ce projet dedans
3. Va dans l'onglet **Actions**
4. Lance le workflow **Build APK**
5. Quand c'est fini, télécharge l'artefact `Brouillard-debug`
6. Installe l'`app-debug.apk` sur ton téléphone

### Première utilisation

- Accepte la permission de localisation
- Appuie sur **Démarrer**
- Marche un peu dehors
- Les cases grises apparaissent là où tu es passé

## Notes

- L'enregistrement s'arrête quand tu quittes l'application (version simple)
- Plus tard on pourra ajouter le suivi en arrière-plan + vraie carte
