import {TimerPipe} from './timer.pipe';

describe('TimerPipe', () => {
    const pipe = new TimerPipe();

    it('pads single digits with a leading zero', () => {
        expect(pipe.transform(0)).toBe('00');
        expect(pipe.transform(7)).toBe('07');
    });

    it('keeps two-digit values unchanged', () => {
        expect(pipe.transform(42)).toBe('42');
    });
});
