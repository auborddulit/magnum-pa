# Suivi

## Étapes
- [ ] 1. Projet vide avec le kit, compilé et installé sur le téléphone
- [ ] 2. Réglages Nextcloud, « Enregistrer et tester », affichage des tâches
- [ ] 3. Boîte mail, liens d'une tâche, mails liés, sans IA
- [ ] 4. PDF : pièces jointes, import, partage, rangement dans `Assistant-IA/`
- [ ] 5. IA en mode test : point, questions, brouillons, lecture de devis
- [ ] 6. Réponses aux questions et bloc dans la note de la tâche
- [ ] 7. Dépôt des brouillons dans le dossier Brouillons
- [ ] 8. Passage hebdomadaire et notification
- [ ] 9. Recherche de contacts sur le Web

## Décisions prises
- Nom : Magnum P.A. (P.A. pour *personal assistant*). Icône : une bulle de
  dialogue moustachue, moustache droite et épaisse.
- App Android, dans un dépôt à part. Elle reprend le socle de John McClean,
  dont la version Android sera abandonnée au profit du Raspberry Pi.
- Point de départ : une liste dédiée dans Nextcloud Tâches. L'app ne lit
  qu'elle.
- Liens d'une tâche : contacts, noms de domaine et mots-clés, rattachés dans
  l'app. Un seul lien suffit, y compris des mots-clés seuls : l'app liste alors
  les contacts trouvés dans les mails, à rattacher d'un geste.
- Questions et réponses dans l'app, synchronisées dans la note de la tâche.
- PDF : pièces jointes des mails, import depuis l'app, partage Android
  (FairScan). Dossier Nextcloud : `Assistant-IA/`.
- Recherche de contacts sur le Web : oui, à la demande, tâche par tâche, pour
  des professionnels seulement. Appel séparé, qui ne voit ni mail ni PDF.
  Résultats « à vérifier », avec leur source.
- L'app n'envoie rien, ne supprime rien et démarre en mode test.
- Un passage par semaine, le lundi vers 12 h, plus le bouton « Faire le point ».
- Brouillons : jamais déposés d'office. L'utilisateur les lit dans l'app, puis
  touche « Déposer dans Brouillons ».
- Maquette de l'accueil : base validée, puis retravaillée pour des choix
  rapides (`maquettes/01-accueil.png`, à valider), avec l'écran d'une tâche
  (`02-tache.png`) et le partage d'un PDF (`03-partage.png`).
- Une décision, un geste : les questions arrivent avec des réponses à toucher,
  les brouillons avec « Lire » et « Déposer », depuis l'accueil.
- Vocabulaire : passage, point, « Faire le point », « À toi », « Déposer ».

## Questions en attente
- Valider les trois maquettes retravaillées.
- Après une réponse, l'app refait le point de la tâche tout de suite (un appel
  à l'IA de plus). À confirmer, ou attendre le passage suivant.
- Modèle par défaut : Sonnet proposé pour la rédaction et les devis. À
  confirmer après les premiers essais (qualité et coût).
- Recherche sur le Web : faut-il pouvoir la relancer d'office à chaque
  passage pour certaines tâches, ou toujours à la main ?
- Métier, ton et signature de l'utilisateur : la réponse va dans l'app, jamais
  dans ce dépôt.
