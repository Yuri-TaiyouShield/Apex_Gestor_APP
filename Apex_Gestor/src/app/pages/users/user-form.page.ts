import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent, IonIcon } from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { buildUsuarioPayload } from '../../core/entity-payload';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  nonBlankValidator,
  readControlError,
  strongPasswordValidator
} from '../../core/form-validators';
import { Perfil, Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexErrorSummaryComponent,
  ApexFormActionsComponent,
  ApexFormSectionComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import { USER_LIST_DEFAULTS, canAssignProfileRole } from './users.constants';

@Component({
  selector: 'app-user-form',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    IonContent,
    IonIcon,
    ApexErrorSummaryComponent,
    ApexFormActionsComponent,
    ApexFormSectionComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page user-form-page">
        <apex-page-header
          kicker="Pessoas e Acessos"
          [title]="isEdit() ? 'Editar funcionário' : 'Novo funcionário'"
          [subtitle]="isEdit() ? 'Atualize nome, login, perfil RBAC ou redefina a senha.' : 'Cadastre o usuário com perfil de acesso adequado às permissões da empresa.'"
          [breadcrumbs]="breadcrumbs()"
        >
          @if (isEdit()) {
            <apex-status-badge [tone]="form.controls.status.value === 0 ? 'neutral' : 'success'">
              {{ form.controls.status.value === 0 ? 'Inativo' : 'Ativo' }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card apex-skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
          </section>
        } @else {
          @if (targetProtected()) {
            <div class="apex-banner is-warning" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Perfil protegido por hierarquia RBAC</strong>
                <p>Somente proprietários ou SYSADMIN podem alterar ou desativar contas com este nível de perfil.</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o usuário"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Dados do colaborador" description="Nome completo e data de nascimento." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="nome">Nome completo <span class="apex-field-req">*</span></label>
                <input id="nome" type="text" maxlength="45" class="apex-field-control" formControlName="nome" [class.is-invalid]="hasError(form.controls.nome)" />
                @if (controlError(form.controls.nome); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dataNascimento">Data de nascimento</label>
                <input id="dataNascimento" type="date" class="apex-field-control" formControlName="dataNascimento" />
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Credenciais e perfil RBAC" description="Login único, senha forte e perfil de permissões." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="login">Login de acesso <span class="apex-field-req">*</span></label>
                <input id="login" type="text" maxlength="45" autocomplete="username" class="apex-field-control apex-mono" formControlName="login" [class.is-invalid]="hasError(form.controls.login)" />
                @if (controlError(form.controls.login); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="perfilId">Perfil de acesso <span class="apex-field-req">*</span></label>
                <select id="perfilId" class="apex-field-control" formControlName="perfilId" [class.is-invalid]="hasError(form.controls.perfilId)">
                  <option [ngValue]="null">Selecione um perfil...</option>
                  @for (perfil of profiles(); track perfil.idPerfil) {
                    <option [ngValue]="perfil.idPerfil" [disabled]="!canAssignProfile(perfil.nome)">
                      {{ perfil.nome }}{{ !canAssignProfile(perfil.nome) ? ' (restrito)' : '' }}
                    </option>
                  }
                </select>
                @if (controlError(form.controls.perfilId); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="senha">
                  {{ isEdit() ? 'Nova senha (opcional)' : 'Senha inicial' }}
                  @if (!isEdit()) {
                    <span class="apex-field-req">*</span>
                  }
                </label>
                <input
                  id="senha"
                  type="password"
                  autocomplete="new-password"
                  class="apex-field-control"
                  formControlName="senha"
                  [placeholder]="isEdit() ? 'Deixe em branco para manter a atual' : 'Mín. 8 caracteres fortes'"
                  [class.is-invalid]="hasError(form.controls.senha)"
                />
                @if (controlError(form.controls.senha); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                } @else {
                  <small class="apex-field-hint">Exige 8+ caracteres com maiúscula, minúscula, número e símbolo.</small>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="status">Status operacional</label>
                <select id="status" class="apex-field-control" formControlName="status">
                  <option [ngValue]="1">Ativo</option>
                  @if (isEdit()) {
                    <option [ngValue]="0">Inativo</option>
                  }
                </select>
                @if (!isEdit()) {
                  <small class="apex-field-hint">Novos usuários iniciam ativos.</small>
                }
              </div>
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar funcionário'"
              [saveAndContinueLabel]="isEdit() ? null : 'Salvar e continuar'"
              [loading]="saving()"
              [disabled]="targetProtected()"
              (submitted)="save(false)"
              (saveAndContinue)="save(true)"
              (cancelled)="cancel()"
            />
          </form>
        }
      </main>
    </ion-content>
  `,
  styles: [`.user-form-page { display: grid; gap: 16px; }`]
})
export class UserFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly userId = signal<number | null>(null);
  readonly isEdit = computed(() => this.userId() !== null);
  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly targetProtected = signal(false);
  readonly loadedName = signal('');
  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);
  readonly profiles = signal<Perfil[]>([]);

  readonly form = this.fb.group({
    nome: this.fb.nonNullable.control('', [nonBlankValidator()]),
    login: this.fb.nonNullable.control('', [nonBlankValidator()]),
    senha: this.fb.nonNullable.control('', [strongPasswordValidator(() => !this.isEdit())]),
    dataNascimento: this.fb.nonNullable.control(''),
    perfilId: this.fb.control<number | null>(null, [Validators.required]),
    status: this.fb.nonNullable.control<number>(1)
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Funcionários e Usuários', link: '/users' }
    ];
    if (this.isEdit()) {
      base.push({ label: this.loadedName().trim() || `#${this.userId()}`, link: `/users/${this.userId()}` });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Novo funcionário' });
    }
    return base;
  });

  constructor() {
    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.userId.set(Math.trunc(id));
      this.loadProfilesAndRecord(Math.trunc(id));
    } else {
      this.form.controls.status.disable({ emitEvent: false });
      this.loadProfiles();
    }
  }

  canAssignProfile(profileName?: string): boolean {
    return canAssignProfileRole(profileName, this.session.roles());
  }

  hasError(control: AbstractControl): boolean {
    return control.invalid && (control.touched || this.submittedAttempt());
  }

  controlError(control: AbstractControl): string | null {
    return readControlError(control, this.submittedAttempt());
  }

  save(continueCreating: boolean): void {
    if (this.saving() || this.targetProtected()) return;

    this.submittedAttempt.set(true);
    clearServerFieldErrors(this.form);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.markAllAsTouched();
    this.form.updateValueAndValidity();

    if (this.form.invalid) {
      this.errorMessage.set('Preencha os campos obrigatórios destacados antes de salvar.');
      return;
    }

    const raw = this.form.getRawValue();
    const payload = buildUsuarioPayload(
      {
        ...raw,
        idUsuario: this.userId() ?? undefined,
        perfilId: raw.perfilId ?? undefined
      },
      { isEdit: this.isEdit() }
    );

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<Usuario>('/api/usuarios', this.userId()!, payload)
      : this.api.create<Usuario>('/api/usuarios', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const name = saved?.nome || raw.nome;
          this.toast.success(
            this.isEdit()
              ? `Usuário "${name}" atualizado com sucesso.`
              : `Usuário "${name}" cadastrado com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const queryParams = readCrudReturnQueryParams(
            'users',
            resolveAuthUserScope(this.auth),
            USER_LIST_DEFAULTS,
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate(['/users'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os dados do usuário.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(flattenApiErrorMessages(parsed).filter((m) => m !== parsed.message));
          this.errorTraceId.set(parsed.traceId);
          applyServerFieldErrors(this.form, parsed.fieldErrors, {
            perfil: 'perfilId',
            'perfil.idPerfil': 'perfilId'
          });
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form.dirty && !this.saving()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas neste usuário. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const queryParams = readCrudReturnQueryParams(
      'users',
      resolveAuthUserScope(this.auth),
      USER_LIST_DEFAULTS
    );
    void this.router.navigate(['/users'], { queryParams });
  }

  private loadProfiles(): void {
    this.api
      .list<Perfil>('/api/perfis')
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of([] as Perfil[]))
      )
      .subscribe((list) => {
        this.profiles.set(list.filter((p) => p.status !== 0));
      });
  }

  private loadProfilesAndRecord(id: number): void {
    this.loadingRecord.set(true);
    forkJoin({
      profiles: this.api.list<Perfil>('/api/perfis').pipe(catchError(() => of([] as Perfil[]))),
      user: this.api.getById<Usuario>('/api/usuarios', id)
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: ({ profiles, user }) => {
          const list = profiles.filter((p) => p.status !== 0 || p.idPerfil === user.perfil?.idPerfil);
          if (user.perfil?.idPerfil && !list.some((p) => p.idPerfil === user.perfil?.idPerfil)) {
            list.unshift({
              idPerfil: user.perfil.idPerfil,
              nome: user.perfil.nome ?? `#${user.perfil.idPerfil}`,
              status: user.perfil.status
            });
          }
          this.profiles.set(list);
          this.loadedName.set(user.nome ?? '');

          const birth =
            typeof user.dataNascimento === 'string' && user.dataNascimento.length >= 10
              ? user.dataNascimento.slice(0, 10)
              : '';

          this.form.patchValue({
            nome: user.nome ?? '',
            login: user.login ?? '',
            senha: '',
            dataNascimento: birth,
            perfilId: user.perfil?.idPerfil ?? null,
            status: user.status ?? 1
          });

          const isProtected = !this.canAssignProfile(user.perfil?.nome);
          this.targetProtected.set(isProtected);
          if (isProtected) {
            this.form.disable({ emitEvent: false });
          }
          this.form.markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o usuário.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private resetForNextEntry(): void {
    this.submittedAttempt.set(false);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.reset({ status: 1 });
    this.form.controls.status.disable({ emitEvent: false });
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }
}
