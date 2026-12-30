import { Component, OnInit, inject, input } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MedicalRecordService } from '../../services/medical-record.service';
import { RECORD_STATUSES, RecordStatus } from '../../core/models';
import { errorMessage } from '../../core/http-utils';

@Component({
  selector: 'app-record-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="row justify-content-center">
      <div class="col-lg-6">
        <a routerLink="/medical-documents/records" class="text-decoration-none small"><i class="bi bi-arrow-left"></i> Back to records</a>
        <div class="card mt-2">
          <div class="card-body p-4">
            <h1 class="h5 mb-4">{{ id() ? 'Edit record #' + id() : 'New medical record' }}</h1>
            @if (error) { <div class="alert alert-danger py-2">{{ error }}</div> }
            <form [formGroup]="form" (ngSubmit)="save()" novalidate>
              <div class="mb-3">
                <label class="form-label" for="patientId">Patient ID</label>
                <input id="patientId" type="number" min="1" class="form-control" formControlName="patientId"
                       [class.is-invalid]="form.controls.patientId.invalid && form.controls.patientId.touched">
                <div class="invalid-feedback">A valid patient id (from the user service) is required.</div>
                <div class="form-text">The patient is checked against user-service when it is available.</div>
              </div>
              <div class="mb-4">
                <label class="form-label" for="status">Status</label>
                <select id="status" class="form-select" formControlName="status">
                  @for (s of statuses; track s) { <option [value]="s">{{ s }}</option> }
                </select>
              </div>
              <div class="d-flex justify-content-end gap-2">
                <a routerLink="/medical-documents/records" class="btn btn-light">Cancel</a>
                <button type="submit" class="btn btn-primary" [disabled]="saving">
                  @if (saving) { <span class="spinner-border spinner-border-sm me-1"></span> }
                  Save
                </button>
              </div>
            </form>
          </div>
        </div>
      </div>
    </div>
  `
})
export class RecordFormComponent implements OnInit {
  /** Route param bound through withComponentInputBinding (undefined when creating). */
  id = input<string>();

  private fb = inject(FormBuilder);
  private api = inject(MedicalRecordService);
  private router = inject(Router);

  readonly statuses = RECORD_STATUSES;
  saving = false;
  error = '';

  form = this.fb.nonNullable.group({
    patientId: [null as number | null, [Validators.required, Validators.min(1)]],
    status: ['ACTIVE' as RecordStatus, Validators.required]
  });

  ngOnInit(): void {
    const id = this.id();
    if (id) {
      this.api.getById(+id).subscribe({
        next: r => this.form.patchValue({ patientId: r.patientId, status: r.status }),
        error: err => this.error = errorMessage(err)
      });
    }
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const body = { patientId: Number(value.patientId), status: value.status };
    const id = this.id();
    this.saving = true;
    const request$ = id ? this.api.update(+id, body) : this.api.create(body);
    request$.subscribe({
      next: r => this.router.navigate(['/medical-documents/records', r.id]),
      error: err => { this.error = errorMessage(err); this.saving = false; }
    });
  }
}
