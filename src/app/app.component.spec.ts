import {TestBed} from '@angular/core/testing';
import {AppModule} from './app.module';
import {AppComponent} from './app.component';

describe('AppComponent', () => {
    beforeEach(() => TestBed.configureTestingModule({imports: [AppModule]}));

    it('renders the timer type selector', () => {
        const fixture = TestBed.createComponent(AppComponent);
        fixture.detectChanges();
        const el: HTMLElement = fixture.nativeElement;
        expect(el.querySelector('app-timers mat-select#type')).not.toBeNull();
        expect(el.textContent).toContain('Timers type');
    });
});
