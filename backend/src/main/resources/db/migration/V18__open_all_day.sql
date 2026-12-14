-- F-PRO-02 : parkings ouverts 24 h/24.
ALTER TABLE parking_opening_hours
    ADD COLUMN all_day boolean NOT NULL DEFAULT false;
