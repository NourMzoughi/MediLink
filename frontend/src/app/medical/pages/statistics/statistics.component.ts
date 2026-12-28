import { Component, OnInit, inject } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { BaseChartDirective } from 'ng2-charts';
import { ChartConfiguration } from 'chart.js';
import { MedicalRecordService } from '../../services/medical-record.service';
import { Stats } from '../../core/models';
import { errorMessage } from '../../core/http-utils';

const PALETTE = ['#0d6efd', '#20c997', '#ffc107', '#dc3545', '#6f42c1', '#fd7e14', '#0dcaf0', '#6c757d'];
const STATUS_COLORS: Record<string, string> = { ACTIVE: '#198754', ARCHIVED: '#6c757d', CLOSED: '#dc3545' };

@Component({
  selector: 'app-statistics',
  standalone: true,
  imports: [BaseChartDirective, DecimalPipe],
  templateUrl: './statistics.component.html'
})
export class StatisticsComponent implements OnInit {
  private api = inject(MedicalRecordService);

  stats: Stats | null = null;
  error = '';

  statusChart?: ChartConfiguration<'doughnut'>['data'];
  typeChart?: ChartConfiguration<'pie'>['data'];
  monthChart?: ChartConfiguration<'line'>['data'];
  conditionChart?: ChartConfiguration<'bar'>['data'];
  doctorChart?: ChartConfiguration<'bar'>['data'];

  readonly doughnutOptions: ChartConfiguration<'doughnut'>['options'] = {
    responsive: true, maintainAspectRatio: false, plugins: { legend: { position: 'bottom' } }
  };
  readonly pieOptions: ChartConfiguration<'pie'>['options'] = {
    responsive: true, maintainAspectRatio: false, plugins: { legend: { position: 'bottom' } }
  };
  readonly lineOptions: ChartConfiguration<'line'>['options'] = {
    responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
    scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
  };
  readonly barOptions: ChartConfiguration<'bar'>['options'] = {
    responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
    scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
  };
  readonly horizontalBarOptions: ChartConfiguration<'bar'>['options'] = {
    indexAxis: 'y', responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
    scales: { x: { beginAtZero: true, ticks: { precision: 0 } } }
  };

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.stats().subscribe({
      next: s => { this.stats = s; this.buildCharts(s); this.error = ''; },
      error: err => this.error = errorMessage(err)
    });
  }

  private buildCharts(s: Stats): void {
    const statusLabels = Object.keys(s.recordsByStatus);
    this.statusChart = {
      labels: statusLabels,
      datasets: [{
        data: statusLabels.map(l => s.recordsByStatus[l]),
        backgroundColor: statusLabels.map(l => STATUS_COLORS[l] ?? '#adb5bd')
      }]
    };
    const typeLabels = Object.keys(s.documentsByType);
    this.typeChart = {
      labels: typeLabels,
      datasets: [{ data: typeLabels.map(l => s.documentsByType[l]), backgroundColor: PALETTE }]
    };
    this.monthChart = {
      labels: s.recordsPerMonth.map(x => x.label),
      datasets: [{
        data: s.recordsPerMonth.map(x => x.count), label: 'Records', fill: true, tension: 0.35,
        borderColor: '#0d6efd', backgroundColor: 'rgba(13,110,253,0.15)', pointBackgroundColor: '#0d6efd'
      }]
    };
    this.conditionChart = {
      labels: s.topConditions.map(x => x.label),
      datasets: [{ data: s.topConditions.map(x => x.count), label: 'Patients', backgroundColor: '#20c997', borderRadius: 4 }]
    };
    this.doctorChart = {
      labels: s.notesPerDoctor.map(x => x.label),
      datasets: [{ data: s.notesPerDoctor.map(x => x.count), label: 'Notes', backgroundColor: '#6f42c1', borderRadius: 4 }]
    };
  }
}
