import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';

/** Page de connexion (identifiant et mot de passe). */
@Component({
  selector: 'app-connexion',
  standalone: true,
  imports: [FormsModule],
  template: `
  <div class="fond">
    <form class="boite" (ngSubmit)="connecter()">
      <p class="rep">RÉPUBLIQUE DU SÉNÉGAL<br><small>Un Peuple — Un But — Une Foi</small></p>
      <h1>Comptabilité des matières</h1>
      <p class="sous-titre">Ministère de l'Agriculture, de la Souveraineté alimentaire et de l'Élevage</p>
      @if (information()) { <div class="alerte-ligne INFO">{{ information() }}</div> }
      <label class="champ">Identifiant <input name="login" [(ngModel)]="login" autocomplete="username" required></label>
      <label class="champ">Mot de passe <input name="mdp" type="password" [(ngModel)]="motDePasse" autocomplete="current-password" required></label>
      @if (erreur()) { <div class="alerte-ligne CRITIQUE">{{ erreur() }}</div> }
      <button type="submit" [disabled]="enCours()">Se connecter</button>
    </form>
  </div>`,
  styles: [`
    .fond { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg, var(--vert-900), var(--vert-700)); padding: 1rem; }
    .boite { background: #fff; padding: 2rem; border-radius: 8px; width: min(420px, 100%); display: flex; flex-direction: column; gap: .9rem; border-top: 5px solid var(--or); text-align: center; }
    .boite label { text-align: left; } .rep { margin: 0; font-weight: 700; font-size: .85rem; } .rep small { font-weight: 400; font-style: italic; }
    button { justify-content: center; padding: .65rem; }`]
})
export class ConnexionComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  login = '';
  motDePasse = '';
  erreur = signal('');
  enCours = signal(false);
  /** Motif de la dernière déconnexion automatique, transmis par AuthService. */
  information = signal(({
    inactivite: 'Vous avez été déconnecté après une période d\'inactivité. Reconnectez-vous.',
    session: 'Votre session a expiré ou a été fermée (déconnexion ou changement de mot de passe). Reconnectez-vous.'
  } as Record<string, string>)[inject(ActivatedRoute).snapshot.queryParamMap.get('raison') ?? ''] ?? '');

  connecter() {
    this.enCours.set(true);
    this.erreur.set('');
    this.auth.connecter(this.login, this.motDePasse).subscribe({
      next: s => this.router.navigate([s.utilisateur.motDePasseAChanger ? '/mon-compte' : '/tableau-de-bord']),
      error: e => {
        this.erreur.set(e.error?.message ?? (e.status === 429 ? 'Trop de tentatives de connexion depuis ce poste. Réessayez dans une minute.' : 'Identifiants invalides'));
        this.enCours.set(false);
      }
    });
  }
}
