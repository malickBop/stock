import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { NotificationService } from '../core/notification.service';
import { ReferentielStore } from '../core/referentiel.store';

/** Changement du mot de passe de l'utilisateur connecté ; obligatoire après la création du compte ou une réinitialisation. */
@Component({
  selector: 'app-mon-compte',
  standalone: true,
  imports: [FormsModule],
  template: `
  <h1>Mon mot de passe</h1>
  <form class="carte" (ngSubmit)="changer()">
    @if (auth.utilisateur()?.motDePasseAChanger) {
      <div class="alerte-ligne CRITIQUE">Votre mot de passe a été défini par l'administrateur. Choisissez un mot de passe personnel avant de continuer.</div>
    }
    <label class="champ">Mot de passe actuel <input name="ancien" type="password" [(ngModel)]="ancien" autocomplete="current-password" required></label>
    <label class="champ">Nouveau mot de passe (10 caractères minimum) <input name="nouveau" type="password" [(ngModel)]="nouveau" autocomplete="new-password" required minlength="10"></label>
    <label class="champ">Confirmation du nouveau mot de passe <input name="confirmation" type="password" [(ngModel)]="confirmation" autocomplete="new-password" required></label>
    @if (erreur()) { <div class="alerte-ligne CRITIQUE">{{ erreur() }}</div> }
    <p class="aide">Le changement ferme vos sessions ouvertes sur les autres postes.</p>
    <div><button type="submit" [disabled]="enCours()">Changer le mot de passe</button></div>
  </form>`,
  styles: [`.carte { max-width: 480px; display: flex; flex-direction: column; gap: .8rem; } .aide { margin: 0; color: var(--gris-600); font-size: .8rem; }`]
})
export class MonCompteComponent {
  auth = inject(AuthService);
  private router = inject(Router);
  private notif = inject(NotificationService);
  private store = inject(ReferentielStore);
  ancien = '';
  nouveau = '';
  confirmation = '';
  erreur = signal('');
  enCours = signal(false);

  changer() {
    this.erreur.set(this.controler());
    if (this.erreur()) return;
    this.enCours.set(true);
    this.auth.changerMotDePasse(this.ancien, this.nouveau).subscribe({
      next: () => {
        this.notif.succes('Mot de passe changé');
        this.store.charger();
        this.router.navigate(['/tableau-de-bord']);
      },
      error: () => this.enCours.set(false)
    });
  }

  private controler(): string {
    if (this.nouveau.length < 10) return 'Le nouveau mot de passe doit contenir au moins 10 caractères.';
    if (this.nouveau !== this.confirmation) return 'La confirmation ne correspond pas au nouveau mot de passe.';
    if (this.nouveau === this.ancien) return 'Le nouveau mot de passe doit être différent de l\'actuel.';
    return '';
  }
}
