import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type Params = Record<string, string | number | boolean | null | undefined>;

/** Accès typé à l'API REST GCM (préfixe /api, proxifié vers le backend). */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  get<T>(url: string, params?: Params): Observable<T> {
    return this.http.get<T>('/api' + url, { params: this.params(params) });
  }

  post<T>(url: string, body: unknown = {}, params?: Params): Observable<T> {
    return this.http.post<T>('/api' + url, body, { params: this.params(params) });
  }

  put<T>(url: string, body: unknown): Observable<T> {
    return this.http.put<T>('/api' + url, body);
  }

  patch<T>(url: string, body: unknown): Observable<T> {
    return this.http.patch<T>('/api' + url, body);
  }

  delete<T>(url: string): Observable<T> {
    return this.http.delete<T>('/api' + url);
  }

  upload<T>(url: string, champs: Record<string, string | Blob | Blob[] | null | undefined>): Observable<T> {
    const fd = new FormData();
    // Un tableau de fichiers est envoyé en plusieurs parties portant le même nom (import de plusieurs pièces).
    Object.entries(champs).forEach(([k, v]) => {
      if (Array.isArray(v)) v.forEach(f => fd.append(k, f));
      else if (v !== null && v !== undefined && v !== '') fd.append(k, v);
    });
    return this.http.post<T>('/api' + url, fd);
  }

  /** Télécharge un fichier binaire (PDF, DOCX, CSV, XLSX) en conservant le nom proposé par le serveur. */
  telecharger(url: string, params?: Params): void {
    this.http.get('/api' + url, { params: this.params(params), responseType: 'blob', observe: 'response' }).subscribe(r => {
      const cd = r.headers.get('Content-Disposition') ?? '';
      const etoile = /filename\*=UTF-8''([^;]+)/i.exec(cd);
      const simple = /filename="?([^";]+)"?/i.exec(cd);
      const nom = etoile ? decodeURIComponent(etoile[1]) : simple?.[1] ?? 'document';
      const a = document.createElement('a');
      a.href = URL.createObjectURL(r.body!);
      a.download = nom;
      a.click();
      URL.revokeObjectURL(a.href);
    });
  }

  private params(p?: Params): HttpParams {
    let hp = new HttpParams();
    Object.entries(p ?? {}).forEach(([k, v]) => { if (v !== null && v !== undefined && v !== '') hp = hp.set(k, String(v)); });
    return hp;
  }
}
