base_thickness = 2;
base_width = 80;
base_height = 130;
bottom_wall_height = 30;
wall_thickness = 2;
top_offset = -2;
//top_offset = 10;

$fn=20;


module bottom() {
    color("Green") {
        translate([-(base_width/2),-(base_height/2),0]) {
            cube([base_width, base_height, base_thickness]);
        }
    }
} 

module right_wall() {
    difference() {   
        union() {
            // wall
            translate([-base_width/2, base_height/2-wall_thickness, base_thickness]) {
                color("Red") {
                    cube([base_width, wall_thickness, bottom_wall_height]);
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
    translate([base_width/2+2, base_height/2-6, -5]) {
        rotate([0, 0, 45]) {
            cube([5, 20, base_thickness+bottom_wall_height*5]);
        }
    }
}


module top_bezel_corner() {
    // corner-column
    translate([38, 63, 28]) {
        rotate([0, 0, 90]) {
            cylinder(h=4, r=3);
        }
    }
    
    // edge
    translate([40, 62.5, 28]) {
        rotate([0, 0, 90]) {
            cube([6,80,4]);
        }
    }
    
    // edge
    rotate([0,0,90]) {
        translate([40, -41.5, 28]) {
            rotate([0, 0, 90]) {
                cube([4,160,4]);
            }
        }   
    }
}

module top() {
    difference() { 
        
        union() {         
          
            // Bezel so the top fits into the bottom nicely.
            difference() { 
                color("Purple") {
                    translate([-(base_width/2),-(base_height/2),bottom_wall_height + 2 + top_offset]) {
                        cube([base_width, base_height, base_thickness*3]);
                    }
                }    
          
                color("Red") {
                    translate([-(base_width/2-4),-(base_height/2-8),bottom_wall_height + -1 + top_offset]) {
                        cube([base_width-8, base_height-16, base_thickness*3]);
                    }
                }   
                
                top_bezel_corner();
                mirror([0,1,0]) {
                    top_bezel_corner();
                }
                mirror([1,0,0]) {
                    top_bezel_corner();
                    mirror([0,1,0]) {
                        top_bezel_corner();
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
        
        // Cutout for NeoPixel LED Ring
        color("Green") {
             translate([-45,-1,20]) {
                  cube([15, 3, 20]);
             }
        } 
    }  
}

 
 
    

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module topAndBottom() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                right_wall();
            }
            // back
            translate([-38, -base_height/2, base_thickness]) {
                rotate([0,0,90]) {
                    cube([128, wall_thickness, bottom_wall_height]);
                }
            }
            
            // front
            translate([40, -base_height/2, base_thickness]) {
                rotate([0,0,90]) {
                    cube([128, wall_thickness, bottom_wall_height]);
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
            
            translate([0,0,60]) {
                //top();
            }
        }
        
        // Switch cut-out
        translate([15, 70, 16]) {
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

rotate([0,180,0]) {
    //top();
}
topAndBottom();

    



 





