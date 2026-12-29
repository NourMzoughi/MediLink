export interface HealthEvent {
  id: number;
  title: string;
  description: string;
  type: string;
  city: string;
  location: string;
  startDate: string;
  endDate: string;
  capacity: number;
  status: string;
  organizerId: number;
  occupied?: number;
  availablePlaces?: number;
  ownStatus?: string;
}