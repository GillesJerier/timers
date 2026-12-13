import {TestBed} from '@angular/core/testing';
import {BehaviorSubject} from 'rxjs';
import {MatDialogModule} from '@angular/material/dialog';
import {TimersService} from './timers.service';

describe('TimersService', () => {
    let service: TimersService;

    beforeEach(() => {
        vi.useFakeTimers();
        TestBed.configureTestingModule({imports: [MatDialogModule]});
        service = TestBed.inject(TimersService);
    });

    afterEach(() => vi.useRealTimers());

    it('exposes the three timer types', () => {
        expect(service.timersType.map(t => t.type)).toEqual(['COUNTDOWN', 'INTERVAL', 'EMOM']);
    });

    it('pausable timer ticks once per second and completes after capTime ticks', () => {
        const paused = new BehaviorSubject(false);
        let ticks = 0;
        let completed = false;
        service.getPausableTimer(paused, 3).subscribe({next: () => ticks++, complete: () => completed = true});

        vi.advanceTimersByTime(2000);
        expect(ticks).toBe(2);
        expect(completed).toBe(false);

        vi.advanceTimersByTime(1000);
        expect(ticks).toBe(3);
        expect(completed).toBe(true);
    });

    it('pausable timer does not count ticks while paused', () => {
        const paused = new BehaviorSubject(false);
        let ticks = 0;
        service.getPausableTimer(paused, 10).subscribe(() => ticks++);

        vi.advanceTimersByTime(2000);
        paused.next(true);
        vi.advanceTimersByTime(5000);
        expect(ticks).toBe(2);

        paused.next(false);
        vi.advanceTimersByTime(1000);
        expect(ticks).toBe(3);
    });
});
