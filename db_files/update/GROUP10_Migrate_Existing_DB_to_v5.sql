-- Upgrades an ALREADY-LOADED G10_edsatraffic (old 5-table script) to the 11-table model.
-- Run once, top to bottom. Back up first (mysqldump G10_edsatraffic > backup.sql).
-- Not run against a live MySQL server here; stop at the first error and tell me.
USE G10_edsatraffic;

CREATE TABLE barangay (brgycode VARCHAR(8) NOT NULL PRIMARY KEY, brgyname VARCHAR(80) NOT NULL, revno INT UNSIGNED NOT NULL DEFAULT 1) ENGINE=InnoDB;
CREATE TABLE manufacturer (mfrcode VARCHAR(8) NOT NULL PRIMARY KEY, mfrname VARCHAR(100) NULL) ENGINE=InnoDB;
CREATE TABLE vehclassguide (vehclass ENUM('Car','Motorcycle','Bus','Jeepney','Truck','Other') NOT NULL PRIMARY KEY, description VARCHAR(45) NOT NULL, required INT NOT NULL) ENGINE=InnoDB;
CREATE TABLE camera (devno VARCHAR(12) NOT NULL PRIMARY KEY, resmp DECIMAL(6,2) NULL, nightmod ENUM('None','LowLight','Infrared') NULL) ENGINE=InnoDB;
CREATE TABLE radar (devno VARCHAR(12) NOT NULL PRIMARY KEY, freqghz DECIMAL(8,3) NULL, rangem DECIMAL(8,2) NULL) ENGINE=InnoDB;
CREATE TABLE timestamps (create_time TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP, update_time TIMESTAMP NULL) ENGINE=InnoDB;

-- Copy data out of the old wide tables
INSERT INTO barangay (brgycode, brgyname) SELECT DISTINCT brgycode, brgyname FROM point;
INSERT INTO manufacturer (mfrcode, mfrname) SELECT DISTINCT mfrcode, mfrname FROM device;
INSERT INTO camera (devno, resmp, nightmod) SELECT devno, resmp, nightmod FROM device WHERE devtype='Camera';
INSERT INTO radar (devno, freqghz, rangem) SELECT devno, freqghz, rangem FROM device WHERE devtype='Radar';
INSERT INTO vehclassguide (vehclass, description, required) VALUES
 ('Car','Passenger cars, taxis, SUVs, passenger vans',1),
 ('Motorcycle','Two-wheel motor vehicles',1),
 ('Bus','Guide-defined buses and minibuses',1),
 ('Jeepney','Traditional and modern jeepneys',1),
 ('Truck','Pickups, cargo vans, goods vehicles',1),
 ('Other','Outside other classes or unresolved class',1);

-- Slim down point and device, then add the new foreign keys
ALTER TABLE point DROP COLUMN brgyname,
  ADD CONSTRAINT fk_point_barangay1 FOREIGN KEY (brgycode) REFERENCES barangay(brgycode) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE device DROP COLUMN mfrname, DROP COLUMN resmp, DROP COLUMN nightmod, DROP COLUMN freqghz, DROP COLUMN rangem,
  ADD CONSTRAINT fk_device_manufacturer1 FOREIGN KEY (mfrcode) REFERENCES manufacturer(mfrcode) ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE camera ADD CONSTRAINT fk_camera_device FOREIGN KEY (devno) REFERENCES device(devno) ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE radar  ADD CONSTRAINT fk_radar_device  FOREIGN KEY (devno) REFERENCES device(devno) ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE vehcount ADD CONSTRAINT vehcount_ibfk_2 FOREIGN KEY (vehclass) REFERENCES vehclassguide(vehclass) ON DELETE NO ACTION ON UPDATE NO ACTION;
-- radarcal now points to radar instead of device
ALTER TABLE radarcal DROP FOREIGN KEY radarcal_ibfk_1;
ALTER TABLE radarcal ADD CONSTRAINT radarcal_ibfk_1 FOREIGN KEY (devno) REFERENCES radar(devno) ON DELETE RESTRICT ON UPDATE RESTRICT;
