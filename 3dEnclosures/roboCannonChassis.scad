$fn=52;

module bottom() {
    color("Green") {
        translate([-40, -65, 0]) {
            cube([80, 130, 2]);
        }
    }
} 

module right_wall() {
    difference() {   
        union() {
            // wall
            translate([-40, 63, 2]) {
                color("Red") {
                    cube([80, 2, 30]);
                }
            }
            
            // AC-duct
            translate([-12, 64, 20]) {
                rotate([90,0,0]) {
                    translate([-10, -18, 0]) {
                        cube([20, 15, 12]);
                    }
                }            
            }
        }
        // AC-duct cut-outs
        union() {
            translate([-12,25,0]) {
                translate([0, 42, 24]) {
                    rotate([90,0,0]) {
                        color("Purple") {
                            cylinder(h=25, r=9);
                        }
                    }
                }
                translate([-10, 38, 17]) {
                    rotate([90,0,0]) {
                        color("Yellow") {
                            cube([20, 20, 23]);
                        }
                    }
                }  
                translate([-12, 33, 10]) {
                    rotate([0,90,0]) {
                        color("Green") {
                            cylinder(h=30, r=3);
                        }
                    }
                }   
            }
        }     
    }
}

module left_wall() {
    // wall
    translate([-40, 63, 2]) {
        color("Red") {
            cube([80, 2, 30]);
        }
    }
}

module corner_column() {
    translate([38, 63, 2]) {
        color("Blue") {
            rotate([0, 0, 90]) {
                cylinder(h=30, r=2);
            }
        }
    }
}

module corner_bevel() {
    translate([42, 59, -5]) {
        rotate([0, 0, 45]) {
            cube([5, 20, 152]);
        }
    }
}


module top_bezel_corner() {
    // corner-column
    translate([38, 63, 24]) {
        rotate([0, 0, 90]) {
            cylinder(h=8, r=3);
        }
    }
    
    // edge
    translate([40, 62.5, 24]) {
        rotate([0, 0, 90]) {
            cube([6,80,8]);
        }
    }
    
    // edge
    rotate([0,0,90]) {
        translate([40, -41.5, 24]) {
            rotate([0, 0, 90]) {
                cube([4,160,8]);
            }
        }   
    }
}

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module body() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                left_wall();
            }
            // back
            translate([-38, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 30]);
                }
            }
            
            // front
            translate([40, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 30]);
                }
            }
            bottom();
                        
            // Bean standoffs
            difference() {
                color("Yellow") {
                    translate([26, -29, 2]) {
                        cylinder(h=30, r=4);
                    }
                    translate([26, 20, 2]) {
                        cylinder(h=30, r=4);
                    } 
                }   
                
                color("Orange") {
                    translate([26, -26, 11]) {
                        cylinder(h=30, r=1.5);
                    }
                    translate([26, 17, 11]) {
                        cylinder(h=30, r=1.5);
                    }        
                }              
            }
            
            corner_column();
            mirror([0,1,0]) {
                corner_column();
            }
            mirror([1,0,0]) {
                corner_column();
                mirror([0,1,0]) {
                    corner_column();
                }
            }   
        }
        
        // Toggle cut-out
        translate([25, 70, 16]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
    
        // Switch cut-out
        translate([10, 70, 16]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
        
        corner_bevel();
        mirror([0,1,0]) {
            corner_bevel();
        }
        mirror([1,0,0]) {
            corner_bevel();
            mirror([0,1,0]) {
                corner_bevel();
            }
        }
        
    
    }
}

module mount() {
    color("Green") {
        translate([-27, -65, -50]) {
            difference() {
                cube([55, 130, 27]);
                rotate([90, 0, 0]) {
                    translate([27.5, 0, -140]) {
                        cylinder(h=150, r=24.25);
                    }
                }
            }    
        }
    }
} 



body();
mount();

    



 





